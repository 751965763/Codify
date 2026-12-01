package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.PracticeCommand;
import io.github.kevin.codify.security.AiAccessPolicy;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.PracticeCommandMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import io.github.kevin.codify.web.dto.req.GradeRequest;
import io.github.kevin.codify.web.dto.resp.GradeResultDTO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("自动评分内部契约")
class ExamGradeServiceImplTest {

    private final ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
    private final ExamQuestionMapper examQuestionMapper = mock(ExamQuestionMapper.class);
    private final PracticeCommandMapper practiceCommandMapper = mock(PracticeCommandMapper.class);
    private final AiAccessPolicy accessPolicy = mock(AiAccessPolicy.class);
    private final ExamGradeServiceImpl service = new ExamGradeServiceImpl(
            examRecordMapper, examQuestionMapper, practiceCommandMapper,
            mock(PracticeSessionMapper.class), accessPolicy);

    @Test
    @DisplayName("评分先校验教师身份，身份失败时不读取记录")
    void grade_rejectsBeforeRecordLookupWhenAuthorizationFails() {
        when(accessPolicy.authorizeTeacher("exam:grade"))
                .thenThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "拒绝访问"));
        GradeRequest request = new GradeRequest();
        request.setExamRecordId(5L);

        assertThatThrownBy(() -> service.grade(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("拒绝访问");
        verifyNoInteractions(examRecordMapper, examQuestionMapper, practiceCommandMapper);
    }

    @Test
    @DisplayName("评分拒绝跨组织记录且不写回成绩")
    void grade_rejectsOutOfScopeRecordBeforeUpdate() {
        AiAccessPolicy.Operator operator = new AiAccessPolicy.Operator(9L, 2L, false, false);
        when(accessPolicy.authorizeTeacher("exam:grade")).thenReturn(operator);
        ExamRecord record = new ExamRecord();
        record.setId(5L);
        record.setUserId(100L);
        record.setStatus("IN_PROGRESS");
        when(examRecordMapper.selectById(5L)).thenReturn(record);
        doThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "跨组织拒绝"))
                .when(accessPolicy).assertRecordAccess(operator, record);
        GradeRequest request = new GradeRequest();
        request.setExamRecordId(5L);

        assertThatThrownBy(() -> service.grade(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("跨组织拒绝");
        verify(examRecordMapper, never()).updateById(any(ExamRecord.class));
        verifyNoInteractions(examQuestionMapper, practiceCommandMapper);
    }

    @Test
    @DisplayName("已完成但未评分的练习可以自动评分")
    void gradeAcceptsSubmittedPractice() {
        AiAccessPolicy.Operator operator = new AiAccessPolicy.Operator(9L, 2L, false, false);
        when(accessPolicy.authorizeTeacher("exam:grade")).thenReturn(operator);
        ExamRecord record = new ExamRecord();
        record.setId(5L);
        record.setQuestionId(3L);
        record.setUserId(8L);
        record.setStatus("SUBMITTED");
        when(examRecordMapper.selectById(5L)).thenReturn(record);
        ExamQuestion question = new ExamQuestion();
        question.setId(3L);
        question.setScore(100);
        question.setReferenceAnswer("{\"commands\":[{\"command\":\"pwd\"}]}");
        when(examQuestionMapper.selectById(3L)).thenReturn(question);
        GradeRequest request = new GradeRequest();
        request.setExamRecordId(5L);
        request.setCommands(List.of("pwd"));

        GradeResultDTO result = service.grade(request);

        assertThat(result.getScore()).isEqualTo(100);
        assertThat(record.getStatus()).isEqualTo("GRADED");
        verify(examRecordMapper).updateById(record);
    }

    @Test
    @DisplayName("按记录与题目 ID 评分且不暴露实体参数")
    void gradeInternalUsesIdsAndCommandStrings() {
        ExamQuestion question = new ExamQuestion();
        question.setId(3L);
        question.setScore(100);
        question.setReferenceAnswer("""
                {"commands":[{"command":"ls -la"},{"command":"cat /etc/hosts"}]}
                """);
        when(examQuestionMapper.selectById(3L)).thenReturn(question);

        GradeResultDTO result = service.gradeInternal(5L, 3L, List.of("ls -la", "wrong"));

        assertThat(result.getRecordId()).isEqualTo(5L);
        assertThat(result.getScore()).isEqualTo(50);
        assertThat(result.getMatched()).isEqualTo(1);
        assertThat(result.getDetails()).hasSize(2);
    }

    @Test
    @DisplayName("缺少记录或题目 ID 时拒绝评分")
    void gradeInternalRejectsMissingIds() {
        assertThatThrownBy(() -> service.gradeInternal(null, 3L, List.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能为空");
        assertThatThrownBy(() -> service.gradeInternal(5L, null, List.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能为空");
    }

    @Test
    @DisplayName("历史命令查询只返回命令字符串")
    void loadActualCommandsMapsContents() {
        PracticeCommand first = new PracticeCommand();
        first.setContent("pwd");
        PracticeCommand second = new PracticeCommand();
        second.setContent("ls");
        when(practiceCommandMapper.selectList(org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(first, second));

        assertThat(service.loadActualCommandsForRecord(8L, 2L, 4L))
                .containsExactly("pwd", "ls");
    }
}
