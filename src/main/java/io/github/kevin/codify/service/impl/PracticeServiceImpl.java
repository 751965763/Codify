package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.PracticeCommand;
import io.github.kevin.codify.entity.PracticeSession;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.PracticeCommandMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import io.github.kevin.codify.mapper.projection.RankPO;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.web.vo.RankRecordVO;
import io.github.kevin.codify.web.vo.RankVO;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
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
        PracticeSession existing = practiceSessionMapper.selectLatestByUserHostAndStatus(
                userId, hostId, "ONGOING", 1);
        if (existing != null) {
            return existing.getId();
        }
        return startSession(userId, hostId);
    }

    @Override
    @Transactional(readOnly = true)
    public void validateSessionAccess(Long sessionId, Long userId, Long hostId) {
        if (userId == null || hostId == null || sessionId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "练习会话身份信息不完整");
        }
        PracticeSession session = practiceSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习会话不存在");
        }
        if (!userId.equals(session.getUserId()) || !hostId.equals(session.getHostId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权使用该练习会话");
        }
    }

    @Override
    @Transactional
    public void recordCommand(Long sessionId, String content) {
        if (content == null) {
            return;
        }
        // 清洗 xterm.js 原始数据：去除 \r \n 等控制字符并 trim
        String cleaned = content.replace("\r", "").replace("\n", "").trim();
        log.debug("记录练习命令 sessionId={}, 字符数={}", sessionId, cleaned.length());
        // 跳过空内容或单字符（xterm.js 逐键发送的独立按键）
        if (cleaned.isEmpty() || cleaned.length() <= 1) {
            return;
        }
        // 跳过纯控制字符的内容
        if (cleaned.chars().allMatch(c -> c < 32)) {
            return;
        }
        // 同一事务先锁会话行，串行化该会话的命令写入；MAX(seq) 避免删除记录后重号。
        if (practiceCommandMapper.lockById(sessionId) == 0) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习会话不存在");
        }
        int seq = practiceCommandMapper.nextSequence(sessionId);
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
        return toRankList(examRecordMapper.rankList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<RankVO> rankTop(int limit) {
        int cappedLimit = Math.min(100, Math.max(1, limit));
        return toRankList(examRecordMapper.rankTop(cappedLimit));
    }

    private List<RankVO> toRankList(List<RankPO> rows) {
        return rows.stream().map(po -> {
            RankVO vo = new RankVO();
            vo.setUserId(po.getUserId());
            vo.setUsername(po.getUsername());
            vo.setNickname(po.getNickname());
            vo.setSessionCount(po.getSessionCount());
            vo.setTotalScore(po.getTotalScore());
            vo.setRank(po.getRank());
            return vo;
        }).toList();
    }

    /**
     * 排行榜明细（V13）：返回该用户已评分的练习记录，与主榜同源同口径。
     */
    @Override
    @Transactional(readOnly = true)
    public List<RankRecordVO> listRankRecords(Long userId) {
        return examRecordMapper.listRankRecords(userId).stream().map(po -> {
            RankRecordVO vo = new RankRecordVO();
            vo.setRecordId(po.getRecordId());
            vo.setQuestionTitle(po.getQuestionTitle());
            vo.setHostName(po.getHostName());
            vo.setHostIp(po.getHostIp());
            vo.setStartTime(po.getStartTime());
            vo.setDurationSec(po.getDurationSec());
            vo.setScore(po.getScore());
            vo.setManualScore(po.getManualScore());
            vo.setDisplayScore(po.getDisplayScore());
            vo.setStatus(po.getStatus());
            return vo;
        }).toList();
    }
}
