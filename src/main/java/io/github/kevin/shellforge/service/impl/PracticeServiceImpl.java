package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.shellforge.entity.PracticeCommand;
import io.github.kevin.shellforge.entity.PracticeSession;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.mapper.ExamRecordMapper;
import io.github.kevin.shellforge.mapper.PracticeCommandMapper;
import io.github.kevin.shellforge.mapper.PracticeSessionMapper;
import io.github.kevin.shellforge.mapper.UserMapper;
import io.github.kevin.shellforge.service.PracticeService;
import io.github.kevin.shellforge.web.vo.RankRecordVO;
import io.github.kevin.shellforge.web.vo.RankVO;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * SSH 练习会话与评分业务实现。
 *
 * <p>评分规则（ruleVersion=v1）：
 * <pre>
 *   score = min(100, 60 + commandCount * 2 + min(20, durationSec / 30))
 * </pre>
 * 即基础分 60，每条有效命令 +2（上不封顶至 100），时长每 30 秒额外 +1（最多 +20）。
 * 命令计数与时长均以数据库落库的命令记录与会话开始时间为唯一来源，保证一致。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PracticeServiceImpl implements PracticeService {

    private static final int SCORE_BASE = 60;
    private static final int SCORE_PER_COMMAND = 2;
    private static final int SCORE_DURATION_CAP = 20;
    private static final int SCORE_MAX = 100;
    private static final String RULE_VERSION = "v1";

    private final PracticeSessionMapper practiceSessionMapper;
    private final PracticeCommandMapper practiceCommandMapper;
    private final UserMapper userMapper;
    private final ExamRecordMapper examRecordMapper;

    @Override
    @Transactional
    public Long startSession(Long userId, Long hostId) {
        LocalDateTime now = LocalDateTime.now();
        PracticeSession session = new PracticeSession();
        session.setUserId(userId);
        session.setHostId(hostId);
        session.setStartTime(now);
        session.setStatus("ONGOING");
        session.setCreatedAt(now);
        session.setUpdatedAt(now);
        practiceSessionMapper.insert(session);
        return session.getId();
    }

    @Override
    @Transactional
    public Long findOrStartSession(Long userId, Long hostId) {
        // 先查已有 ONGOING 会话（ExamRecord 入口可能已创建）
        PracticeSession existing = practiceSessionMapper.selectOne(
                new QueryWrapper<PracticeSession>()
                        .eq("user_id", userId)
                        .eq("host_id", hostId)
                        .eq("status", "ONGOING")
                        .orderByDesc("id")
                        .last("LIMIT 1"));
        if (existing != null) {
            return existing.getId();
        }
        return startSession(userId, hostId);
    }

    @Override
    @Transactional
    public void recordCommand(Long sessionId, String content) {
        if (content == null) {
            return;
        }
        // 清洗 xterm.js 原始数据：去除 \r \n 等控制字符并 trim
        String cleaned = content.replace("\r", "").replace("\n", "").trim();
        log.debug("记录练习命令 sessionId={}, 原始内容={}, 清洗后={}",
                sessionId,
                content.replace("\r", "\\r").replace("\n", "\\n"),
                cleaned);
        // 跳过空内容或单字符（xterm.js 逐键发送的独立按键）
        if (cleaned.isEmpty() || cleaned.length() <= 1) {
            return;
        }
        // 跳过纯控制字符的内容
        if (cleaned.chars().allMatch(c -> c < 32)) {
            return;
        }
        int seq = practiceCommandMapper
                        .selectCount(new QueryWrapper<PracticeCommand>().eq("session_id", sessionId))
                        .intValue()
                + 1;
        PracticeCommand command = new PracticeCommand();
        command.setSessionId(sessionId);
        command.setSeq(seq);
        command.setContent(cleaned);
        command.setCreatedAt(LocalDateTime.now());
        practiceCommandMapper.insert(command);
    }

    @Override
    @Transactional
    public void finishSession(Long sessionId) {
        PracticeSession session = practiceSessionMapper.selectById(sessionId);
        if (session == null || "SCORED".equals(session.getStatus())) {
            return;
        }
        int commandCount = practiceCommandMapper
                .selectCount(new QueryWrapper<PracticeCommand>().eq("session_id", sessionId))
                .intValue();
        long durationSec = 0;
        if (session.getStartTime() != null) {
            durationSec = Duration.between(session.getStartTime(), LocalDateTime.now()).getSeconds();
        }
        int score =
                Math.min(
                        SCORE_MAX,
                        SCORE_BASE
                                + commandCount * SCORE_PER_COMMAND
                                + Math.min(SCORE_DURATION_CAP, (int) (durationSec / 30)));

        LocalDateTime now = LocalDateTime.now();
        session.setCommandCount(commandCount);
        session.setDurationSec((int) durationSec);
        session.setScore(score);
        session.setEndTime(now);
        session.setStatus("SCORED");
        session.setRuleVersion(RULE_VERSION);
        session.setUpdatedAt(now);
        practiceSessionMapper.updateById(session);
        log.info("练习会话 {} 评分完成：命令数={}, 时长={}s, 分数={}", sessionId, commandCount, durationSec, score);
    }

    /**
     * 排行榜（V13 口径统一）。
     *
     * <p>过去按 practice_session.score 聚合，但该分数是「60 + 命令数×2 + 时长/30」的
     * 活跃度估算，与练习提交评分（前端提取命令 → 参考答案比对 → 写入 exam_record.score）
     * 是两套口径，导致名次失真。现改为直接聚合 exam_record 的真实得分，
     * 教师改分（manual_score）也会立即反映到排名。
     */
    @Override
    @Transactional(readOnly = true)
    public List<RankVO> rankList() {
        List<RankVO> list = examRecordMapper.rankList();
        List<User> users = userMapper.selectList(null);
        Map<Long, String> usernameMap = users.stream()
                .collect(Collectors.toMap(User::getId, User::getUsername, (a, b) -> a, LinkedHashMap::new));
        Map<Long, String> nicknameMap = users.stream()
                .collect(Collectors.toMap(User::getId,
                        u -> u.getNickname() == null ? "" : u.getNickname(),
                        (a, b) -> a, LinkedHashMap::new));

        // 稠密排名：按总分降序，并列名次相同，下一名次自增
        int rank = 0;
        Long prevScore = null;
        for (RankVO vo : list) {
            vo.setUsername(usernameMap.get(vo.getUserId()));
            vo.setNickname(nicknameMap.get(vo.getUserId()));
            Long total = vo.getTotalScore();
            if (prevScore == null || !Objects.equals(prevScore, total)) {
                rank++;
                prevScore = total;
            }
            vo.setRank(rank);
        }
        return list;
    }

    /**
     * 排行榜明细（V13）：返回该用户已评分的练习记录，与主榜同源同口径。
     */
    @Override
    @Transactional(readOnly = true)
    public List<RankRecordVO> listRankRecords(Long userId) {
        return examRecordMapper.listRankRecords(userId);
    }
}
