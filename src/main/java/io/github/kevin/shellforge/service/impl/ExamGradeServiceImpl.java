package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.entity.ExamQuestion;
import io.github.kevin.shellforge.entity.ExamRecord;
import io.github.kevin.shellforge.entity.PracticeCommand;
import io.github.kevin.shellforge.entity.PracticeSession;
import io.github.kevin.shellforge.mapper.ExamQuestionMapper;
import io.github.kevin.shellforge.mapper.ExamRecordMapper;
import io.github.kevin.shellforge.mapper.PracticeCommandMapper;
import io.github.kevin.shellforge.mapper.PracticeSessionMapper;
import io.github.kevin.shellforge.service.ExamGradeService;
import io.github.kevin.shellforge.web.dto.GradeRequest;
import io.github.kevin.shellforge.web.dto.GradeResultDTO;
import io.github.kevin.shellforge.web.dto.GradeResultDTO.MatchDetail;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 自动评分业务服务实现（命令序列比对）。
 *
 * <p>参考答案 JSON Schema（V5 v1）：
 * <pre>{@code
 * {
 *   "type": "command-sequence",
 *   "version": "v1",
 *   "commands": [
 *     { "command": "ls -la /var/log", "required": true },
 *     { "command": "cat /etc/hosts", "required": false }
 *   ],
 *   "options": {
 *     "ignoreCase": true,
 *     "ignoreWhitespace": true,
 *     "partialMatch": false
 *   }
 * }
 * }</pre>
 *
 * <p>V11 重构：比对逻辑抽取为纯函数 {@link #gradeInternal(ExamRecord, List)}
 * （不校验状态、不落库），供练习完整评分链路与「重跑自动评分 / 考试交卷建议分」复用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamGradeServiceImpl implements ExamGradeService {

    private final ExamRecordMapper examRecordMapper;
    private final ExamQuestionMapper examQuestionMapper;
    private final PracticeCommandMapper practiceCommandMapper;
    private final PracticeSessionMapper practiceSessionMapper;

    /** Jackson ObjectMapper（Spring Boot 4.1.0 不自动提供 bean，使用静态实例）。 */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    @Transactional
    public GradeResultDTO grade(GradeRequest request) {
        Long examRecordId = request.getExamRecordId();
        if (examRecordId == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "练习记录 ID 不能为空");
        }

        // 1. 查询 ExamRecord
        ExamRecord record = examRecordMapper.selectById(examRecordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + examRecordId);
        }
        if (!"IN_PROGRESS".equals(record.getStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "练习记录状态不允许评分，当前状态: " + record.getStatus());
        }

        // 2. 实际命令：优先采用客户端从终端 buffer 解析的命令（不再依赖失效的逐键落库），
        //    否则回退 practice_command 表（兼容旧数据 / 旧客户端）
        List<PracticeCommand> actualCommands;
        List<String> clientCommands = request.getCommands();
        if (clientCommands != null && !clientCommands.isEmpty()) {
            log.info("评分请求 examRecordId={}, 收到客户端命令数={}, 命令列表={}",
                    examRecordId, clientCommands.size(), clientCommands);
            actualCommands = clientCommands.stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(c -> {
                        PracticeCommand pc = new PracticeCommand();
                        pc.setContent(c);
                        return pc;
                    })
                    .toList();
        } else {
            actualCommands = loadActualCommandsForRecord(record);
            log.info("评分请求 examRecordId={}, 未收到客户端命令，回退到 practice_command, 条数={}",
                    examRecordId, actualCommands.size());
        }

        // 3. 纯函数比对（不落库）
        GradeResultDTO result = gradeInternal(record, actualCommands);

        // 4. 更新 ExamRecord（完整评分链路才落库；重跑路径走 ai_score，见 ExamRecordServiceImpl.regrade）
        record.setScore(result.getScore());
        record.setScoreDetail(buildScoreDetailJson(result));
        record.setStatus("GRADED");
        record.setEndTime(LocalDateTime.now());
        if (record.getStartTime() != null) {
            record.setDurationSec(
                    (int) java.time.Duration.between(record.getStartTime(),
                            record.getEndTime()).getSeconds());
        }
        record.setUpdatedAt(LocalDateTime.now());
        examRecordMapper.updateById(record);
        return result;
    }

    @Override
    public GradeResultDTO gradeInternal(ExamRecord record, List<PracticeCommand> actualCommands) {
        if (record == null || record.getQuestionId() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "练习记录或题目 ID 不能为空");
        }

        // 1. 查询 ExamQuestion → 获取参考答案和分值
        ExamQuestion question = examQuestionMapper.selectById(record.getQuestionId());
        if (question == null) {
            throw new BusinessException(ApiCode.NOT_FOUND,
                    "题目不存在: " + record.getQuestionId());
        }

        // 2. 解析参考答案 JSON
        ReferenceAnswer refAnswer = parseReferenceAnswer(question.getReferenceAnswer());
        if (refAnswer == null || refAnswer.commands == null || refAnswer.commands.isEmpty()) {
            throw new BusinessException(ApiCode.INTERNAL, "参考答案为空或格式错误");
        }

        // 3. 命令序列比对
        AnswerOptions options = refAnswer.options != null
                ? refAnswer.options : new AnswerOptions();
        List<MatchDetail> details = new ArrayList<>();
        int matched = 0;
        int total = refAnswer.commands.size();
        List<PracticeCommand> commands = actualCommands != null ? actualCommands : List.of();

        for (int i = 0; i < total; i++) {
            CommandExpect expect = refAnswer.commands.get(i);
            String expectedCmd = normalize(expect.command, options);
            String actualCmd = "";

            // 按顺序取对应的实际命令（如果实际命令数不足，则视为不匹配）
            boolean match = false;
            if (i < commands.size()) {
                String rawActual = commands.get(i).getContent();
                actualCmd = rawActual != null ? rawActual : "";
                String normalizedActual = normalize(actualCmd, options);
                match = expectedCmd.equals(normalizedActual);
            }

            if (match) {
                matched++;
            }
            details.add(buildDetail(expect.command, actualCmd, match));
        }

        // 4. 计算得分
        double rate = total > 0 ? (double) matched / total : 0.0;
        int score = (int) Math.round(rate * question.getScore());

        // 5. 构建返回结果（不落库，由调用方决定写 score 还是 ai_score）
        GradeResultDTO result = new GradeResultDTO();
        result.setRecordId(record.getId());
        result.setScore(score);
        result.setTotalScore(question.getScore());
        result.setMatched(matched);
        result.setTotal(total);
        result.setRate(Math.round(rate * 10000.0) / 10000.0); // 保留4位小数
        result.setStatus("GRADED");
        result.setDetails(details);
        return result;
    }

    @Override
    public List<PracticeCommand> loadActualCommandsForRecord(ExamRecord record) {
        Long practiceSessionId = resolvePracticeSessionId(record);
        return loadActualCommands(practiceSessionId);
    }

    // ---- 内部类 ----

    /** 参考答案 JSON 解析结构 */
    private static class ReferenceAnswer {
        public String type;
        public String version;
        public List<CommandExpect> commands;
        public AnswerOptions options;
    }

    /** 期望命令 */
    private static class CommandExpect {
        public String command;
        public Boolean required;
    }

    /** 比对选项 */
    private static class AnswerOptions {
        public Boolean ignoreCase = true;
        public Boolean ignoreWhitespace = true;
        public Boolean partialMatch = false;
    }

    // ---- 私有方法 ----

    private ReferenceAnswer parseReferenceAnswer(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(json, ReferenceAnswer.class);
        } catch (Exception e) {
            log.warn("解析参考答案 JSON 失败，回退为纯文本逐行解析: {}", json);
            // 降级方案：把纯文本按行 split，每行作为一条 expected command，支持 `mkdir`、
            // `mkdir\nls\ncat` 这类无 JSON 包裹的简单填写方式。
            ReferenceAnswer fallback = new ReferenceAnswer();
            fallback.commands = new ArrayList<>();
            for (String line : json.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                CommandExpect cmd = new CommandExpect();
                cmd.command = trimmed;
                cmd.required = true;
                fallback.commands.add(cmd);
            }
            fallback.options = new AnswerOptions();
            return fallback;
        }
    }

    private List<PracticeCommand> loadActualCommands(Long practiceSessionId) {
        if (practiceSessionId == null) {
            return List.of();
        }
        return practiceCommandMapper.selectList(
                new QueryWrapper<PracticeCommand>()
                        .eq("session_id", practiceSessionId)
                        .orderByAsc("seq"));
    }

    /**
     * 解析本次练习关联的 practice_session_id。
     *
     * <p>优先用 {@code exam_record.practice_session_id}（ExamRecordServiceImpl 启动时已回填）；
     * 若为 null（旧数据兼容），则按 userId + hostId 反查最近一条有效会话：
     * <ol>
     *   <li>优先匹配 ONGOING 或 IN_PROGRESS 状态（30 分钟内）</li>
     *   <li>若仍为空，放宽到任意状态（30 分钟内，最近一条）</li>
     * </ol>
     */
    private Long resolvePracticeSessionId(ExamRecord record) {
        if (record.getPracticeSessionId() != null) {
            return record.getPracticeSessionId();
        }
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(30);

        // 第一级 fallback：匹配活跃状态
        PracticeSession session = practiceSessionMapper.selectOne(
                new QueryWrapper<PracticeSession>()
                        .eq("user_id", record.getUserId())
                        .eq("host_id", record.getHostId())
                        .in("status", "ONGOING", "IN_PROGRESS")
                        .ge("created_at", cutoff)
                        .orderByDesc("id")
                        .last("LIMIT 1"));
        if (session != null) {
            return session.getId();
        }

        // 第二级 fallback：任意状态（用户可能已结束会话），取最近一条
        PracticeSession anySession = practiceSessionMapper.selectOne(
                new QueryWrapper<PracticeSession>()
                        .eq("user_id", record.getUserId())
                        .eq("host_id", record.getHostId())
                        .ge("created_at", cutoff)
                        .orderByDesc("id")
                        .last("LIMIT 1"));
        return anySession != null ? anySession.getId() : null;
    }

    /**
     * 规范化命令字符串，应用 ignoreCase 和 ignoreWhitespace 选项。
     */
    private String normalize(String cmd, AnswerOptions options) {
        if (cmd == null) {
            return "";
        }
        String result = cmd.trim();
        if (options.ignoreCase != null && options.ignoreCase) {
            result = result.toLowerCase();
        }
        if (options.ignoreWhitespace != null && options.ignoreWhitespace) {
            // 将多空格替换为单空格
            result = result.replaceAll("\\s+", " ");
        }
        return result;
    }

    private MatchDetail buildDetail(String expected, String actual, boolean match) {
        MatchDetail detail = new MatchDetail();
        detail.setExpected(expected);
        detail.setActual(actual);
        detail.setMatch(match);
        return detail;
    }

    /** 由 GradeResultDTO 构建 scoreDetail JSON（matched/total/rate/details）。 */
    private String buildScoreDetailJson(GradeResultDTO result) {
        try {
            Map<String, Object> map = Map.of(
                    "matched", result.getMatched(),
                    "total", result.getTotal(),
                    "rate", result.getRate(),
                    "details", result.getDetails() != null ? result.getDetails() : List.of()
            );
            return OBJECT_MAPPER.writeValueAsString(map);
        } catch (Exception e) {
            log.error("构建 scoreDetail JSON 失败", e);
            return "{}";
        }
    }
}
