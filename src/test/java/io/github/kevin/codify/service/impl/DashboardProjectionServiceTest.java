package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import io.github.kevin.codify.mapper.DashboardMapper;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.mapper.LearningCardMapper;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.projection.DashboardProjection.HelpRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.RecentSubmissionRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.StatusCountRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.StudentCourseRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.StudentSummaryRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.TeacherCourseRow;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.DashboardVO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

@DisplayName("看板 SQL 投影映射与身份失败拒绝")
class DashboardProjectionServiceTest {

    private final DashboardMapper mapper = mock(DashboardMapper.class);
    private final UserService userService = mock(UserService.class);
    private final DashboardServiceImpl service = new DashboardServiceImpl(
            mock(HostMapper.class), mock(PracticeSessionMapper.class), mock(LearningCardMapper.class),
            mock(OrganizationMapper.class), mock(PracticeService.class), mock(EduCourseMapper.class), mapper,
            mock(CodeSnapshotMapper.class), mock(WorkspaceMapper.class), mock(HelpRequestMapper.class), userService);

    @Test
    @DisplayName("学生看板直接映射 SQL 计数与限量结果")
    void studentDashboardMapsSqlProjections() {
        UserDTO me = new UserDTO();
        me.setNickname("同学甲");
        when(userService.getUserDTOById(3L)).thenReturn(me);
        StudentCourseRow course = new StudentCourseRow();
        course.setId(9L);
        course.setName("Linux");
        course.setAssignmentCount(4L);
        course.setMySubmissions(2);
        course.setSnapshotCount(3);
        course.setHelpCount(1L);
        when(mapper.selectStudentCourses(3L)).thenReturn(List.of(course));
        StudentSummaryRow summary = new StudentSummaryRow();
        summary.setSubmissionCount(2L);
        summary.setPendingHelp(1L);
        when(mapper.selectStudentSummary(3L, "PENDING")).thenReturn(summary);
        RecentSubmissionRow submission = new RecentSubmissionRow();
        submission.setSubmissionId(8L);
        submission.setAssignmentTitle("作业一");
        submission.setStudentName(null);
        when(mapper.selectStudentRecentSubmissions(3L, 5)).thenReturn(List.of(submission));
        HelpRow help = new HelpRow();
        help.setId(7L);
        help.setStatus("PENDING");
        when(mapper.selectStudentRecentHelp(3L, 5)).thenReturn(List.of(help));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(3L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(false);

            DashboardVO result = service.dashboard();

            assertThat(result.role()).isEqualTo("student");
            assertThat(result.student().courses()).singleElement().satisfies(item -> {
                assertThat(item.assignmentCount()).isEqualTo(4L);
                assertThat(item.mySubmissions()).isEqualTo(2);
                assertThat(item.snapshotCount()).isEqualTo(3);
                assertThat(item.helpCount()).isEqualTo(1L);
            });
            assertThat(result.student().recentSubmissions()).singleElement()
                    .satisfies(item -> assertThat(item.assignmentTitle()).isEqualTo("作业一"));
            assertThat(result.student().myHelpRequests()).singleElement()
                    .satisfies(item -> assertThat(item.id()).isEqualTo(7L));
            assertThat(result.student().mySubmissionTotal()).isEqualTo(2L);
            assertThat(result.student().pendingHelp()).isEqualTo(1L);
        }
    }

    @Test
    @DisplayName("教师看板保留 SQL 状态分组与教师课程范围")
    void teacherDashboardMapsSqlProjections() {
        when(userService.getUserDTOById(4L)).thenReturn(new UserDTO());
        TeacherCourseRow course = new TeacherCourseRow();
        course.setStudentCount(12L);
        course.setClassCount(2L);
        course.setHelpPending(3L);
        when(mapper.selectTeacherCourses(4L, "PENDING")).thenReturn(List.of(course));
        StatusCountRow status = new StatusCountRow();
        status.setName("PENDING");
        status.setCnt(3L);
        when(mapper.selectTeacherHelpStatus(4L)).thenReturn(List.of(status));
        when(mapper.selectTeacherRecentHelp(4L, 5)).thenReturn(List.of());
        when(mapper.selectTeacherRecentSubmissions(4L, 8)).thenReturn(List.of());
        when(mapper.countTeacherStudents(4L)).thenReturn(12L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(4L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);

            DashboardVO result = service.dashboard();

            assertThat(result.teacher().helpByStatus()).containsEntry("PENDING", 3L);
            assertThat(result.teacher().studentTotal()).isEqualTo(12L);
            assertThat(result.teacher().courses()).singleElement()
                    .satisfies(item -> assertThat(item.studentCount()).isEqualTo(12L));
        }
    }

    @Test
    @DisplayName("身份解析失败时不退回匿名查询")
    void missingIdentityRejectsDashboard() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenThrow(new NotLoginException("未登录", "login", "token"));

            assertThatThrownBy(service::dashboard).isInstanceOf(NotLoginException.class);
            verifyNoInteractions(userService, mapper);
        }
    }
}
