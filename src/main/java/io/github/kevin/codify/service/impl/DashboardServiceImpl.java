package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.enums.HelpRequestStatus;
import io.github.kevin.codify.entity.HelpRequest;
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
import io.github.kevin.codify.service.DashboardService;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.DashboardVO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.vo.DashboardStatsVO;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final HostMapper hostMapper;
    private final PracticeSessionMapper practiceSessionMapper;
    private final LearningCardMapper learningCardMapper;
    private final OrganizationMapper organizationMapper;
    private final PracticeService practiceService;
    private final EduCourseMapper courseMapper;
    private final DashboardMapper dashboardMapper;
    private final CodeSnapshotMapper snapshotMapper;
    private final WorkspaceMapper workspaceMapper;
    private final HelpRequestMapper helpRequestMapper;
    private final UserService userService;

    @Override
    @Transactional(readOnly = true)
    public DashboardStatsVO stats() {
        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setHostTotal(hostMapper.selectCount(null));
        vo.setPracticeSessionTotal(practiceSessionMapper.selectCount(null));
        vo.setLearningCardTotal(learningCardMapper.selectCount(null));
        vo.setOrganizationTotal(organizationMapper.selectCount(null));
        vo.setRankTop(practiceService.rankTop(5));
        return vo;
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardVO dashboard() {
        Long userId = StpUtil.getLoginIdAsLong();
        UserDTO me = userService.getUserDTOById(userId);
        String nickname = me != null && me.getNickname() != null ? me.getNickname() : "同学";
        if (StpUtil.hasRole("super-admin")) {
            return new DashboardVO("admin", nickname, null, null, adminBlock());
        }
        if (StpUtil.hasRole("teacher")) {
            return new DashboardVO("teacher", nickname, null, teacherBlock(userId), null);
        }
        return new DashboardVO("student", nickname, studentBlock(userId), null, null);
    }

    private DashboardVO.StudentBlock studentBlock(Long userId) {
        String pending = HelpRequestStatus.PENDING.getValue();
        List<DashboardVO.StudentCourse> courses = dashboardMapper.selectStudentCourses(userId).stream()
                .map(row -> new DashboardVO.StudentCourse(row.getId(), row.getCode(), row.getName(),
                        row.getAssignmentCount(), row.getMySubmissions(), row.getSnapshotCount(), row.getHelpCount()))
                .toList();
        StudentSummaryRow summary = dashboardMapper.selectStudentSummary(userId, pending);
        List<DashboardVO.RecentSubmission> recent = dashboardMapper
                .selectStudentRecentSubmissions(userId, 5).stream()
                .map(DashboardServiceImpl::toRecentSubmission).toList();
        List<DashboardVO.HelpItem> myHelp = dashboardMapper.selectStudentRecentHelp(userId, 5).stream()
                .map(DashboardServiceImpl::toHelpItem).toList();
        return new DashboardVO.StudentBlock(courses, recent, myHelp,
                summary == null || summary.getSubmissionCount() == null ? 0L : summary.getSubmissionCount(),
                summary == null || summary.getPendingHelp() == null ? 0L : summary.getPendingHelp());
    }

    private DashboardVO.TeacherBlock teacherBlock(Long userId) {
        String pending = HelpRequestStatus.PENDING.getValue();
        List<DashboardVO.TeacherCourse> courses = dashboardMapper.selectTeacherCourses(userId, pending).stream()
                .map(row -> new DashboardVO.TeacherCourse(row.getId(), row.getCode(), row.getName(),
                        row.getStudentCount(), row.getClassCount(), row.getAssignmentCount(), row.getHelpPending()))
                .toList();
        Map<String, Long> helpByStatus = new LinkedHashMap<>();
        for (StatusCountRow row : dashboardMapper.selectTeacherHelpStatus(userId)) {
            helpByStatus.put(row.getName(), row.getCnt());
        }
        List<DashboardVO.HelpItem> recentHelp = dashboardMapper.selectTeacherRecentHelp(userId, 5).stream()
                .map(DashboardServiceImpl::toHelpItem).toList();
        List<DashboardVO.RecentSubmission> recentSubs = dashboardMapper
                .selectTeacherRecentSubmissions(userId, 8).stream()
                .map(DashboardServiceImpl::toRecentSubmission).toList();
        return new DashboardVO.TeacherBlock(courses, recentHelp, helpByStatus, recentSubs,
                dashboardMapper.countTeacherStudents(userId));
    }

    private DashboardVO.AdminBlock adminBlock() {
        return new DashboardVO.AdminBlock(
                userService.count(), courseMapper.selectCount(null),
                snapshotMapper.selectCount(null),
                helpRequestMapper.selectCount(new LambdaQueryWrapper<HelpRequest>()
                        .eq(HelpRequest::getStatus, HelpRequestStatus.PENDING.getValue())),
                workspaceMapper.selectCount(null));
    }

    private static DashboardVO.RecentSubmission toRecentSubmission(RecentSubmissionRow row) {
        return new DashboardVO.RecentSubmission(row.getSubmissionId(), row.getAssignmentTitle(),
                row.getAttemptNo(), row.getGitCommit(), row.getStatus(), row.getScore(),
                row.getSubmittedAt(), row.getStudentName());
    }

    private static DashboardVO.HelpItem toHelpItem(HelpRow row) {
        return new DashboardVO.HelpItem(row.getId(), row.getTitle(), row.getStatus(),
                row.getErrorTags(), row.getCreatedAt(), row.getStudentName());
    }
}
