package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Exam;
import io.github.kevin.codify.entity.ExamSession;
import io.github.kevin.codify.entity.User;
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
import io.github.kevin.codify.service.internal.ExamGradeServiceInternal;
import io.github.kevin.codify.web.dto.req.ExamReviewRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

@DisplayName("考试批阅课程数据范围")
class ExamSessionScopeTest {

    private final ExamSessionMapper sessionMapper = mock(ExamSessionMapper.class);
    private final ExamAnswerMapper answerMapper = mock(ExamAnswerMapper.class);
    private final ExamMapper examMapper = mock(ExamMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ScoreAdjustLogMapper scoreAdjustLogMapper = mock(ScoreAdjustLogMapper.class);
    private final ExamSessionServiceImpl service = new ExamSessionServiceImpl(
            sessionMapper, answerMapper, mock(ExamQuestionRefMapper.class), mock(ExamQuestionMapper.class),
            examMapper, mock(ExamOrgMapper.class), mock(ExamRecordMapper.class), scoreAdjustLogMapper,
            userMapper, mock(OrganizationMapper.class), mock(ExamGradeServiceInternal.class),
            mock(org.springframework.context.ApplicationEventPublisher.class));

    @Test
    @DisplayName("同组织教师不能批阅他人创建的未发布考试，且不写入答案或改分日志")
    void reviewRejectsTeacherWhoDoesNotOwnDraftExam() {
        ExamSession session = new ExamSession();
        session.setId(1L);
        session.setExamId(2L);
        session.setUserId(8L);
        session.setStatus("SUBMITTED");
        when(sessionMapper.selectById(1L)).thenReturn(session);

        Exam exam = new Exam();
        exam.setId(2L);
        exam.setStatus("DRAFT");
        exam.setCreatedBy(6L);
        when(examMapper.selectById(2L)).thenReturn(exam);
        when(userMapper.selectById(7L)).thenReturn(user(7L, 3L));
        when(userMapper.selectById(8L)).thenReturn(user(8L, 3L));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThatThrownBy(() -> service.review(1L, new ExamReviewRequest(), 7L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("本人创建的未发布考试");
        }
        verifyNoInteractions(answerMapper, scoreAdjustLogMapper);
    }

    @Test
    @DisplayName("教师不能查看他人创建的未发布考试成绩列表")
    void resultsRejectTeacherWhoDoesNotOwnDraftExam() {
        Exam exam = new Exam();
        exam.setId(2L);
        exam.setStatus("DRAFT");
        exam.setCreatedBy(6L);
        when(examMapper.selectById(2L)).thenReturn(exam);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThatThrownBy(() -> service.resultsForExam(2L, 7L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("本人创建的未发布考试");
        }
        verifyNoInteractions(sessionMapper, answerMapper);
    }

    private User user(Long id, Long orgId) {
        User user = new User();
        user.setId(id);
        user.setOrgId(orgId);
        return user;
    }
}
