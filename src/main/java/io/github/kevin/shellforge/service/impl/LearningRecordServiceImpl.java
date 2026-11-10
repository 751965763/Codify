package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.common.enums.LearningStatus;
import io.github.kevin.shellforge.entity.LearningCard;
import io.github.kevin.shellforge.entity.LearningRecord;
import io.github.kevin.shellforge.mapper.LearningCardMapper;
import io.github.kevin.shellforge.mapper.LearningRecordMapper;
import io.github.kevin.shellforge.service.LearningRecordService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学习记录业务服务实现（计时 / 完成 / 解锁核心）。
 *
 * <p>学习记录以 {@code (user_id, card_id)} 唯一；重复学习同一卡片复用同一条记录并累计叠加，
 * 累计时长达到要求即置 {@link LearningStatus#DONE}。心跳单跳上限 {@code MAX_DELTA_SEC} 用于防作弊。
 */
@Service
@RequiredArgsConstructor
public class LearningRecordServiceImpl implements LearningRecordService {

    /** 心跳单跳最大累加秒数（防作弊）。 */
    private static final int MAX_DELTA_SEC = 10;

    /** 卡片要求时长的兜底默认值（卡片未配置时）。 */
    private static final int DEFAULT_REQUIRED_SEC = 180;

    /**
     * 要求时长的服务端下限（秒）。
     *
     * <p>业务规定每张卡片标准学习时长为 3 分钟；存量卡片可能配置了更小值
     * （历史下限 15 秒），开始/续学时一律按下限抬升，保证「学满 3 分钟」。
     */
    private static final int MIN_REQUIRED_SEC = 180;

    private final LearningRecordMapper learningRecordMapper;
    private final LearningCardMapper learningCardMapper;

    @Override
    @Transactional
    public LearningRecord startOrResume(Long cardId, Long userId) {
        LearningCard card = learningCardMapper.selectById(cardId);
        if (card == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "学习卡片不存在: " + cardId);
        }
        LearningRecord record = learningRecordMapper.selectOne(
                new QueryWrapper<LearningRecord>().eq("user_id", userId).eq("card_id", cardId));
        if (record == null) {
            record = new LearningRecord();
            record.setUserId(userId);
            record.setCardId(cardId);
            record.setChapterId(card.getChapterId());
            record.setStatus(LearningStatus.LEARNING.getValue());
            record.setAccumulatedDurationSec(0);
            record.setRequiredDurationSec(effectiveRequiredSec(card.getRequiredDurationSec()));
            record.setStartedAt(LocalDateTime.now());
            record.setCreatedAt(LocalDateTime.now());
            record.setUpdatedAt(LocalDateTime.now());
            learningRecordMapper.insert(record);
        } else if (!LearningStatus.DONE.getValue().equals(record.getStatus())) {
            // 存量未完成记录：历史配置可能低于 3 分钟下限，续学时抬升并落库，保证展示与卡口一致
            int effective = effectiveRequiredSec(record.getRequiredDurationSec());
            if (record.getRequiredDurationSec() == null
                    || record.getRequiredDurationSec() != effective) {
                record.setRequiredDurationSec(effective);
                record.setUpdatedAt(LocalDateTime.now());
                learningRecordMapper.updateById(record);
            }
        }
        return record;
    }

    @Override
    @Transactional
    public LearningRecord accumulate(
            Long recordId, Integer deltaSec, Boolean scrollRequired, Boolean readToBottom) {
        LearningRecord record = findById(recordId);
        // 已学完则不再累加（重学策略：DONE 后只查看，不重置）
        if (LearningStatus.DONE.getValue().equals(record.getStatus())) {
            return record;
        }
        int delta = (deltaSec == null) ? 0 : deltaSec;
        if (delta < 0) {
            delta = 0;
        }
        // 防作弊：单跳超过上限则截断
        if (delta > MAX_DELTA_SEC) {
            delta = MAX_DELTA_SEC;
        }
        int accumulated =
                (record.getAccumulatedDurationSec() == null ? 0 : record.getAccumulatedDurationSec())
                        + delta;
        record.setAccumulatedDurationSec(accumulated);

        int required = effectiveRequiredSec(record.getRequiredDurationSec());
        // 双条件：时长累计达标「且」阅读条件满足（内容超出容器时须已滚动到底）才置 DONE
        if (accumulated >= required && readGatePassed(scrollRequired, readToBottom)) {
            record.setStatus(LearningStatus.DONE.getValue());
            record.setCompletedAt(LocalDateTime.now());
        }
        record.setUpdatedAt(LocalDateTime.now());
        learningRecordMapper.updateById(record);
        return record;
    }

    @Override
    @Transactional
    public LearningRecord complete(Long recordId, Boolean scrollRequired, Boolean readToBottom) {
        LearningRecord record = findById(recordId);
        if (!readGatePassed(scrollRequired, readToBottom)) {
            throw new BusinessException(
                    ApiCode.VALIDATION_ERROR, "内容尚未阅读到底部，请滚动到末尾后再完成学习");
        }
        record.setStatus(LearningStatus.DONE.getValue());
        if (record.getCompletedAt() == null) {
            record.setCompletedAt(LocalDateTime.now());
        }
        record.setUpdatedAt(LocalDateTime.now());
        learningRecordMapper.updateById(record);
        return record;
    }

    @Override
    @Transactional(readOnly = true)
    public LearningStatus getStatus(Long cardId, Long userId) {
        LearningRecord record = learningRecordMapper.selectOne(
                new QueryWrapper<LearningRecord>().eq("user_id", userId).eq("card_id", cardId));
        if (record == null) {
            return null;
        }
        return LearningStatus.fromValue(record.getStatus());
    }

    private LearningRecord findById(Long id) {
        LearningRecord record = learningRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "学习记录不存在: " + id);
        }
        return record;
    }

    /**
     * 计算生效的要求时长：空值取默认值，低于 {@link #MIN_REQUIRED_SEC} 的历史配置一律抬升到下限。
     *
     * <p>保证无论卡片如何配置，实际学习都至少需要 {@value #MIN_REQUIRED_SEC} 秒（3 分钟）。
     */
    private static int effectiveRequiredSec(Integer configured) {
        if (configured == null) {
            return DEFAULT_REQUIRED_SEC;
        }
        return Math.max(configured, MIN_REQUIRED_SEC);
    }

    /**
     * 阅读条件（滚到底卡口）是否满足。
     *
     * <p>内容未超出容器（{@code scrollRequired} 为 null/false）时无需滚动，视为满足；
     * 内容超出时必须 {@code readToBottom=true}。字段缺省视为"无需滚动"，兼容旧客户端。
     */
    private static boolean readGatePassed(Boolean scrollRequired, Boolean readToBottom) {
        if (!Boolean.TRUE.equals(scrollRequired)) {
            return true;
        }
        return Boolean.TRUE.equals(readToBottom);
    }

    /** 仅供内部兼容：取当前登录用户 ID（未登录返回 null）。 */
    Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景
        }
        return null;
    }
}
