package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.PracticeCommand;
import io.github.kevin.codify.entity.PracticeSession;
import io.github.kevin.codify.entity.SysAiConfig;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.PracticeCommandMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import io.github.kevin.codify.mapper.SysAiConfigMapper;
import io.github.kevin.codify.security.AiAccessPolicy;
import io.github.kevin.codify.security.AiAccessPolicy.Operator;
import io.github.kevin.codify.web.dto.resp.AiGradeResultDTO;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 评分数据库边界。读取与回写分别使用短事务，HTTP 调用不得进入本服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiGradeTransactionService {

    private final ExamRecordMapper examRecordMapper;
    private final ExamQuestionMapper examQuestionMapper;
    private final PracticeCommandMapper practiceCommandMapper;
    private final PracticeSessionMapper practiceSessionMapper;
    private final SysAiConfigMapper sysAiConfigMapper;
    private final AiAccessPolicy accessPolicy;

    /**
     * 一次评分的只读快照。实体只允许同包评分流程访问，不进入公共方法契约。
     */
    public static final class Snapshot {
        private final Operator operator;
        private final ExamRecord record;
        private final ExamQuestion question;
        private final List<PracticeCommand> commands;
        private final SysAiConfig aiConfig;

        Snapshot(Operator operator, ExamRecord record, ExamQuestion question,
                 List<PracticeCommand> commands, SysAiConfig aiConfig) {
            this.operator = operator;
            this.record = record;
            this.question = question;
            this.commands = commands;
            this.aiConfig = aiConfig;
        }

        Operator operator() {
            return operator;
        }

        ExamRecord record() {
            return record;
        }

        ExamQuestion question() {
            return question;
        }

        List<PracticeCommand> commands() {
            return commands;
        }

        SysAiConfig aiConfig() {
            return aiConfig;
        }
    }

    @Transactional(readOnly = true)
    public Snapshot load(Long examRecordId) {
        Operator operator = accessPolicy.authorize("ai:grade");
        if (examRecordId == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "练习记录 ID 不能为空");
        }
        ExamRecord record = examRecordMapper.selectById(examRecordId);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + examRecordId);
        }
        accessPolicy.assertRecordAccess(operator, record);
        if (record.getQuestionId() == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "练习记录缺少题目信息，拒绝访问");
        }
        ExamQuestion question = examQuestionMapper.selectById(record.getQuestionId());
        if (question == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在: " + record.getQuestionId());
        }
        Long sessionId = resolvePracticeSessionId(record);
        List<PracticeCommand> commands = loadActualCommands(sessionId);
        SysAiConfig aiConfig = sysAiConfigMapper.selectById(1L);
        return new Snapshot(operator, record, question, commands, aiConfig);
    }

    /**
     * 在写事务内重新鉴权并锁定记录，只有状态、归属及全部评分相关字段均未变化才回写。
     */
    @Transactional
    public boolean persistIfUnchanged(Snapshot snapshot, AiGradeResultDTO result, String detailJson) {
        Operator operator = accessPolicy.authorize("ai:grade");
        ExamRecord current = examRecordMapper.selectOne(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getId, snapshot.record().getId())
                .last("FOR UPDATE"));
        if (current == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "练习记录不存在: " + snapshot.record().getId());
        }
        accessPolicy.assertRecordAccess(operator, current);
        if (!sameRecordState(snapshot.record(), current)) {
            log.warn("AI 评分放弃回写，记录已并发变更: recordId={}", current.getId());
            return false;
        }
        ExamRecord update = new ExamRecord();
        update.setId(current.getId());
        update.setAiScore(result.getScore());
        update.setAiScoreDetail(detailJson);
        update.setUpdatedAt(LocalDateTime.now());
        boolean updated = examRecordMapper.updateById(update) > 0;
        if (updated) {
            log.info("AI 评分完成: examRecordId={}, aiScore={}", current.getId(), result.getScore());
        }
        return updated;
    }

    private Long resolvePracticeSessionId(ExamRecord record) {
        if (record.getPracticeSessionId() != null) {
            PracticeSession session = practiceSessionMapper.selectById(record.getPracticeSessionId());
            if (session == null || !record.getUserId().equals(session.getUserId())
                    || !Objects.equals(record.getHostId(), session.getHostId())) {
                throw new BusinessException(ApiCode.FORBIDDEN, "练习记录与练习会话归属不一致，拒绝访问");
            }
            return session.getId();
        }
        if (record.getHostId() == null) {
            return null;
        }
        PracticeSession session = practiceSessionMapper.selectLatestByUserHostAndStatus(
                record.getUserId(), record.getHostId(), "IN_PROGRESS", 1);
        return session != null ? session.getId() : null;
    }

    private List<PracticeCommand> loadActualCommands(Long practiceSessionId) {
        if (practiceSessionId == null) {
            return List.of();
        }
        return practiceCommandMapper.selectList(new LambdaQueryWrapper<PracticeCommand>()
                .eq(PracticeCommand::getSessionId, practiceSessionId)
                .orderByAsc(PracticeCommand::getSeq));
    }

    private boolean sameRecordState(ExamRecord expected, ExamRecord current) {
        return Objects.equals(expected.getId(), current.getId())
                && Objects.equals(expected.getQuestionId(), current.getQuestionId())
                && Objects.equals(expected.getUserId(), current.getUserId())
                && Objects.equals(expected.getHostId(), current.getHostId())
                && Objects.equals(expected.getPracticeSessionId(), current.getPracticeSessionId())
                && Objects.equals(expected.getWorkspaceId(), current.getWorkspaceId())
                && Objects.equals(expected.getSnapshotId(), current.getSnapshotId())
                && Objects.equals(expected.getStartTime(), current.getStartTime())
                && Objects.equals(expected.getEndTime(), current.getEndTime())
                && Objects.equals(expected.getDurationSec(), current.getDurationSec())
                && Objects.equals(expected.getScore(), current.getScore())
                && Objects.equals(expected.getManualScore(), current.getManualScore())
                && Objects.equals(expected.getAdjustComment(), current.getAdjustComment())
                && Objects.equals(expected.getExamAnswerId(), current.getExamAnswerId())
                && Objects.equals(expected.getScoreDetail(), current.getScoreDetail())
                && Objects.equals(expected.getAiScore(), current.getAiScore())
                && Objects.equals(expected.getAiScoreDetail(), current.getAiScoreDetail())
                && Objects.equals(expected.getFinishTime(), current.getFinishTime())
                && Objects.equals(expected.getRevokeTime(), current.getRevokeTime())
                && Objects.equals(expected.getStatus(), current.getStatus())
                && Objects.equals(expected.getCreatedAt(), current.getCreatedAt())
                && Objects.equals(expected.getUpdatedAt(), current.getUpdatedAt());
    }
}
