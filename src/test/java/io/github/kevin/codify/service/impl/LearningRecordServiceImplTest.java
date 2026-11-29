package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.enums.LearningStatus;
import io.github.kevin.codify.entity.LearningRecord;
import io.github.kevin.codify.mapper.LearningCardMapper;
import io.github.kevin.codify.mapper.LearningRecordMapper;
import io.github.kevin.codify.web.dto.resp.LearningRecordDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * {@link LearningRecordServiceImpl} 学习完成「双条件」单元测试（纯 Mockito，不触达数据库）。
 *
 * <p>完成条件：累计时长达到要求 <b>且</b> 阅读条件满足（内容超出容器时须已滚动到底）。
 * 要求时长服务端下限为 180 秒（3 分钟）：存量记录低于下限时按 180 卡口执行。
 * 覆盖：
 * <ul>
 *   <li>accumulate：时长刚好达标但未读到底 → 仍为 LEARNING，时长照常累加；</li>
 *   <li>accumulate：时长达标且已读到底 → DONE，completedAt 非空；</li>
 *   <li>accumulate：存量 required=15 → 按 180 下限卡口，达标前不会 DONE；</li>
 *   <li>complete：未读到底 → 抛 BusinessException 且不落库；</li>
 *   <li>complete：字段缺省（null/null）或无需滚动（false/false）→ 放行，置 DONE（向后兼容）。</li>
 * </ul>
 *
 * <p>未使用任何 Spring 测试注解（{@code @SpringBootTest}/{@code @MockBean} 等），
 * 以适配 Spring Boot 4.1.0（这些注解已不存在）。
 */
@DisplayName("LearningRecordServiceImpl：完成双条件（时长达标 + 滚到底卡口）")
@ExtendWith(MockitoExtension.class)
class LearningRecordServiceImplTest {

    private static final Long RECORD_ID = 1L;

    @Mock
    private LearningRecordMapper learningRecordMapper;

    @Mock
    private LearningCardMapper learningCardMapper;

    @InjectMocks
    private LearningRecordServiceImpl service;

    /** 构造一条「学习中、累计 175 秒、要求 180 秒」的既有记录。 */
    private LearningRecord existingLearningRecord() {
        LearningRecord record = new LearningRecord();
        record.setId(RECORD_ID);
        record.setUserId(7L);
        record.setCardId(9L);
        record.setStatus(LearningStatus.LEARNING.getValue());
        record.setAccumulatedDurationSec(175);
        record.setRequiredDurationSec(180);
        return record;
    }

    @Test
    @DisplayName("accumulate：时长刚好达标但未读到底 → 仍为 LEARNING，时长已累加到 180")
    void accumulate_timeReachedButNotReadToBottom_staysLearning() {
        LearningRecord record = existingLearningRecord();
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(record);

        LearningRecordDTO result = service.accumulate(RECORD_ID, 7L, 5, Boolean.TRUE, Boolean.FALSE);

        assertThat(result.getStatus()).isEqualTo(LearningStatus.LEARNING.getValue());
        assertThat(result.getAccumulatedDurationSec()).isEqualTo(180);
        assertThat(result.getCompletedAt()).isNull();
        verify(learningRecordMapper).updateById(record);
    }

    @Test
    @DisplayName("accumulate：时长达标且已读到底 → DONE 且 completedAt 非空")
    void accumulate_timeReachedAndReadToBottom_done() {
        LearningRecord record = existingLearningRecord();
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(record);

        LearningRecordDTO result = service.accumulate(RECORD_ID, 7L, 5, Boolean.TRUE, Boolean.TRUE);

        assertThat(result.getStatus()).isEqualTo(LearningStatus.DONE.getValue());
        assertThat(result.getAccumulatedDurationSec()).isEqualTo(180);
        assertThat(result.getCompletedAt()).isNotNull();
        verify(learningRecordMapper).updateById(record);
    }

    @Test
    @DisplayName("accumulate：存量 required=15 → 按 180 秒下限卡口，累计不足不会 DONE")
    void accumulate_legacyLowRequired_enforces180Floor() {
        LearningRecord record = existingLearningRecord();
        record.setAccumulatedDurationSec(15);
        record.setRequiredDurationSec(15);
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(record);

        LearningRecordDTO result = service.accumulate(RECORD_ID, 7L, 5, Boolean.FALSE, Boolean.FALSE);

        assertThat(result.getStatus())
                .as("历史低配置记录也须学满 180 秒")
                .isEqualTo(LearningStatus.LEARNING.getValue());
        assertThat(result.getAccumulatedDurationSec()).isEqualTo(20);
    }

    @Test
    @DisplayName("complete：未读到底 → 抛 BusinessException 且不落库")
    void complete_notReadToBottom_throwsAndNoUpdate() {
        LearningRecord record = existingLearningRecord();
        record.setAccumulatedDurationSec(180);
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(record);

        assertThatThrownBy(() -> service.complete(RECORD_ID, 7L, Boolean.TRUE, Boolean.FALSE))
                .isInstanceOf(BusinessException.class);

        verify(learningRecordMapper, never()).updateById(any(LearningRecord.class));
    }

    @Test
    @DisplayName("complete：字段缺省(null/null) 或无需滚动(false/false) → 放行并置 DONE")
    void complete_noScrollRequired_done() {
        LearningRecord recordByDefault = existingLearningRecord();
        recordByDefault.setAccumulatedDurationSec(180);
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(recordByDefault);
        LearningRecordDTO doneByDefault = service.complete(RECORD_ID, 7L, null, null);
        assertThat(doneByDefault.getStatus()).isEqualTo(LearningStatus.DONE.getValue());
        assertThat(doneByDefault.getCompletedAt()).isNotNull();

        LearningRecord recordNoScroll = existingLearningRecord();
        recordNoScroll.setAccumulatedDurationSec(180);
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(recordNoScroll);
        LearningRecordDTO doneNoScroll = service.complete(RECORD_ID, 7L, Boolean.FALSE, Boolean.FALSE);
        assertThat(doneNoScroll.getStatus()).isEqualTo(LearningStatus.DONE.getValue());
        assertThat(doneNoScroll.getCompletedAt()).isNotNull();
    }

    @Test
    @DisplayName("accumulate：记录不属于当前用户时拒绝且不落库")
    void accumulate_recordOwnedByAnotherUser_forbidden() {
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(existingLearningRecord());

        assertThatThrownBy(() -> service.accumulate(RECORD_ID, 8L, 5, false, true))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权操作");

        verify(learningRecordMapper, never()).updateById(any(LearningRecord.class));
    }

    @Test
    @DisplayName("complete：时长不足时拒绝完成且不落库")
    void complete_durationNotReached_forbidden() {
        when(learningRecordMapper.selectById(RECORD_ID)).thenReturn(existingLearningRecord());

        assertThatThrownBy(() -> service.complete(RECORD_ID, 7L, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("时长尚未达到");

        verify(learningRecordMapper, never()).updateById(any(LearningRecord.class));
    }

    @Test
    @DisplayName("complete：未登录用户 fail-close")
    void complete_withoutUser_unauthorized() {
        assertThatThrownBy(() -> service.complete(RECORD_ID, null, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未登录");

        verify(learningRecordMapper, never()).selectById(any());
    }
}
