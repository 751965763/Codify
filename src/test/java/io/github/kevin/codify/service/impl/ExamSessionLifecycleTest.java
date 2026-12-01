package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ExamAnswer;
import io.github.kevin.codify.entity.ExamSession;
import io.github.kevin.codify.mapper.ExamAnswerMapper;
import io.github.kevin.codify.mapper.ExamMapper;
import io.github.kevin.codify.mapper.ExamOrgMapper;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamQuestionRefMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.ExamSessionMapper;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.ScoreAdjustLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.ExamSessionService;
import io.github.kevin.codify.service.internal.ExamGradeServiceInternal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("考试保存、交卷与到期生命周期")
class ExamSessionLifecycleTest {

    private final ExamSessionMapper sessionMapper = mock(ExamSessionMapper.class);
    private final ExamAnswerMapper answerMapper = mock(ExamAnswerMapper.class);
    private final ExamSessionServiceImpl service = new ExamSessionServiceImpl(
            sessionMapper, answerMapper, mock(ExamQuestionRefMapper.class), mock(ExamQuestionMapper.class),
            mock(ExamMapper.class), mock(ExamOrgMapper.class), mock(ExamRecordMapper.class),
            mock(ScoreAdjustLogMapper.class), mock(UserMapper.class), mock(OrganizationMapper.class),
            mock(ExamGradeServiceInternal.class), mock(org.springframework.context.ApplicationEventPublisher.class));

    @Test
    void answerSaveLocksSessionBeforeUpdatingAnswer() {
        ExamSession session = enteredSession();
        ExamAnswer answer = new ExamAnswer();
        answer.setId(11L);
        answer.setSessionId(1L);
        answer.setQuestionType("OBJECTIVE");
        when(sessionMapper.selectForUpdate(1L)).thenReturn(session);
        when(answerMapper.selectById(11L)).thenReturn(answer);

        service.saveObjectiveAnswer(1L, 11L, List.of("A"), 7L);

        verify(sessionMapper).selectForUpdate(1L);
        verify(answerMapper).updateById(answer);
    }

    @Test
    void submittedSessionRejectsAnswerSave() {
        ExamSession session = enteredSession();
        session.setStatus("SUBMITTED");
        when(sessionMapper.selectForUpdate(1L)).thenReturn(session);

        assertThatThrownBy(() -> service.saveObjectiveAnswer(1L, 11L, List.of("A"), 7L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已提交");
        verify(answerMapper, never()).updateById(any(ExamAnswer.class));
    }

    @Test
    void duplicateSubmitDoesNotRegrade() {
        ExamSession session = enteredSession();
        session.setStatus("SUBMITTED");
        when(sessionMapper.selectForUpdate(1L)).thenReturn(session);

        assertThatThrownBy(() -> service.submit(1L, 7L, false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已提交");

        verify(sessionMapper, never()).update(any(), any());
        verify(answerMapper, never()).updateById(any(ExamAnswer.class));
    }

    @Test
    void notExpiredSessionIsNotSubmitted() {
        when(sessionMapper.selectForUpdate(1L)).thenReturn(enteredSession());

        assertThat(service.autoSubmitIfExpired(1L)).isFalse();
        verify(sessionMapper, never()).update(any(), any());
    }

    @Test
    void schedulerDelegatesEachExpiredSession() {
        ExamSessionService sessionService = mock(ExamSessionService.class);
        when(sessionMapper.selectExpiredIds(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(3L, 4L));
        ExamExpiryScheduler scheduler = new ExamExpiryScheduler(sessionMapper, sessionService);

        scheduler.submitExpiredSessions();

        verify(sessionService).autoSubmitIfExpired(3L);
        verify(sessionService).autoSubmitIfExpired(4L);
    }

    private ExamSession enteredSession() {
        ExamSession session = new ExamSession();
        session.setId(1L);
        session.setExamId(2L);
        session.setUserId(7L);
        session.setStatus("ENTERED");
        session.setEnterTime(LocalDateTime.now().minusMinutes(1));
        session.setDeadline(LocalDateTime.now().plusMinutes(10));
        return session;
    }
}
