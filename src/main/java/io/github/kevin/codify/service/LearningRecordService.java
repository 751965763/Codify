package io.github.kevin.codify.service;

import io.github.kevin.codify.common.enums.LearningStatus;
import io.github.kevin.codify.web.dto.resp.LearningRecordDTO;

/**
 * 学习记录业务服务接口（计时 / 完成 / 解锁核心）。
 *
 * <p>「完成」= 时长累计达标 <b>AND</b> 阅读条件满足（内容超出容器时需滚动到底）。
 * 阅读条件由前端上报的 {@code scrollRequired} / {@code readToBottom} 判定，
 * 字段缺省（null/false）视为「无需滚动」，兼容旧客户端。
 */
public interface LearningRecordService {

    /** 开始或续学：已有记录则复用（UPSERT LEARNING），否则新建。 */
    LearningRecordDTO startOrResume(Long cardId, Long userId);

    /** 累加学习时长（单跳上限防作弊）；时长达标且阅读条件满足才自动置 DONE。 */
    LearningRecordDTO accumulate(
            Long recordId, Long userId, Integer deltaSec, Boolean scrollRequired, Boolean readToBottom);

    /** 标记完成（置 DONE）；必须满足时长与阅读条件。 */
    LearningRecordDTO complete(Long recordId, Long userId, Boolean scrollRequired, Boolean readToBottom);

    /** 查询当前用户对某卡片的学习状态（无记录返回 null）。 */
    LearningStatus getStatus(Long cardId, Long userId);
}
