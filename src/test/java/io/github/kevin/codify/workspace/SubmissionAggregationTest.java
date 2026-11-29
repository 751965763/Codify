package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.SysMessageMapper;
import io.github.kevin.codify.mapper.projection.AssignmentAttemptCount;
import io.github.kevin.codify.mapper.projection.SubmissionDetailRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.AssignmentDTO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.ApplicationEventPublisher;

@DisplayName("作业提交查询聚合")
class SubmissionAggregationTest {

    private final EduAssignmentMapper assignmentMapper = mock(EduAssignmentMapper.class);
    private final CodeSubmissionMapper submissionMapper = mock(CodeSubmissionMapper.class);
    private final CourseService courseService = mock(CourseService.class);
    private final AssignmentService assignmentService = new AssignmentService(
            assignmentMapper, submissionMapper, courseService);
    private final SubmissionService submissionService = new SubmissionService(
            assignmentService, mock(WorkspaceService.class), mock(SnapshotService.class),
            mock(WorkspaceGitService.class), courseService, submissionMapper,
            mock(SysMessageMapper.class), mock(ApplicationEventPublisher.class));

    @Test
    @DisplayName("提交列表通过一次 JOIN 投影查询完成用户与快照补充")
    void assignmentDetailsUseSingleJoinedQuery() {
        EduAssignment assignment = assignment(4L, 9L);
        when(assignmentMapper.selectById(4L)).thenReturn(assignment);
        LocalDateTime submittedAt = LocalDateTime.of(2026, 11, 29, 10, 0);
        when(submissionMapper.selectDetailsByAssignment(4L)).thenReturn(List.of(
                new SubmissionDetailRow(7L, 4L, 8L, "student", "学生", 1, "abc123",
                        "SUBMITTED", null, null, null, 2, 1024L, submittedAt, null)));

        List<SubmissionService.SubmissionRow> rows = submissionService.listForAssignment(4L);

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.id()).isEqualTo(7L);
            assertThat(row.username()).isEqualTo("student");
            assertThat(row.fileCount()).isEqualTo(2);
            assertThat(row.sizeBytes()).isEqualTo(1024L);
        });
        verify(submissionMapper).selectDetailsByAssignment(4L);
        verify(submissionMapper, never()).selectList(any());
        verify(submissionMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("Gitea 分支范围通过作业鉴权和已提交学生集合确定")
    void assignmentGiteaScopeUsesSubmittedStudents() {
        when(assignmentMapper.selectById(4L)).thenReturn(assignment(4L, 9L));
        when(submissionMapper.selectStudentIdsByAssignment(4L)).thenReturn(List.of(8L, 10L));

        var scope = submissionService.assignmentSubmissionScope(4L);

        assertThat(scope.courseId()).isEqualTo(9L);
        assertThat(scope.studentIds()).containsExactly(8L, 10L);
        verify(courseService).assertCourseManageable(9L);
    }

    @Test
    @DisplayName("Gitea 分支必须匹配作业且学生确有提交")
    void branchRequiresMatchingAssignmentAndSubmission() {
        when(assignmentMapper.selectById(4L)).thenReturn(assignment(4L, 9L));
        when(submissionMapper.selectCount(any())).thenReturn(1L);

        assertThat(submissionService.authorizedBranchCourseId(4L, "a4-u8")).isEqualTo(9L);

        assertThatThrownBy(() -> submissionService.authorizedBranchCourseId(4L, "a5-u8"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Gitea 分支不存在");
        assertThatThrownBy(() -> submissionService.authorizedBranchCourseId(4L,
                "a999999999999999999999999-u8"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Gitea 分支不存在");
    }

    @Test
    @DisplayName("作业列表通过一次分组查询补充当前用户提交次数")
    void assignmentCountsUseGroupedQuery() {
        when(assignmentMapper.selectList(any())).thenReturn(List.of(
                assignment(4L, 9L), assignment(5L, 9L)));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            when(submissionMapper.countAttemptsByCourseAndUser(9L, 8L))
                    .thenReturn(List.of(new AssignmentAttemptCount(4L, 2L)));

            List<AssignmentDTO> rows = assignmentService.listByCourse(9L);

            assertThat(rows).extracting(AssignmentDTO::attemptCount).containsExactly(2L, 0L);
            verify(submissionMapper).countAttemptsByCourseAndUser(9L, 8L);
            verify(submissionMapper, never()).selectCount(any());
        }
    }

    @Test
    @DisplayName("跨课程详情在读取 enriched 投影前拒绝")
    void authorizedDetailFailsClosedBeforeEnrichment() {
        CodeSubmission submission = new CodeSubmission();
        submission.setId(7L);
        submission.setAssignmentId(4L);
        submission.setStudentId(8L);
        when(submissionMapper.selectById(7L)).thenReturn(submission);
        when(assignmentMapper.selectById(4L)).thenReturn(assignment(4L, 9L));
        doThrow(new BusinessException(ApiCode.FORBIDDEN, "无权管理课程"))
                .when(courseService).assertCourseManageable(9L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThatThrownBy(() -> submissionService.authorizedRow(7L, 99L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权管理课程");
        }
        verify(submissionMapper, never()).selectDetailById(any());
    }

    private EduAssignment assignment(Long id, Long courseId) {
        EduAssignment assignment = new EduAssignment();
        assignment.setId(id);
        assignment.setCourseId(courseId);
        assignment.setTitle("练习");
        return assignment;
    }
}
