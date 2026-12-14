package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.projection.AssignmentAttemptCount;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.AssignmentDTO;
import io.github.kevin.codify.web.dto.req.AssignmentRequest;
import io.github.kevin.codify.web.dto.req.AssignmentTargetRequest;
import io.github.kevin.codify.web.dto.resp.AssignmentTargetDTO;
import io.github.kevin.codify.web.dto.resp.EduAssignmentDTO;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 作业定义服务（Sprint 4，FR-05-01）：教师创建/管理作业，学生按课程可见。
 * 数据范围复用 CourseService.assertCourseManageable（任课教师 / super-admin）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final EduAssignmentMapper assignmentMapper;
    private final CodeSubmissionMapper submissionMapper;
    private final CourseService courseService;
    private final AssignmentTargetService targetService;

    /** 课程下作业列表：教师视角全部字段；学生视角按发布范围过滤，并附带提交次数。 */
    @Transactional(readOnly = true)
    public List<AssignmentDTO> listByCourse(Long courseId) {
        courseService.assertCourseAccess(courseId);
        Long userId = StpUtil.getLoginIdAsLong();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        List<EduAssignment> assignments = assignmentMapper.selectList(
                new QueryWrapper<EduAssignment>().eq("course_id", courseId).orderByAsc("id"));
        Map<Long, Long> attemptCounts = submissionMapper
                .countAttemptsByCourseAndUser(courseId, userId).stream()
                .collect(Collectors.toMap(AssignmentAttemptCount::assignmentId,
                        AssignmentAttemptCount::attemptCount));
        AssignmentTargetService.CourseScopeIndex scopeIndex = targetService.indexCourse(courseId);
        // 任课教师与超管看全部；学生只看发布范围命中自己的作业（G2）
        boolean manageable = courseService.isCourseManageable(courseId);
        AssignmentTargetService.StudentScope scope =
                manageable ? null : targetService.studentScope(courseId, userId);
        return assignments.stream()
                .filter(a -> manageable || isPublished(a))
                .filter(a -> manageable || scopeIndex.isVisible(a.getId(), scope))
                .map(a -> new AssignmentDTO(toDTO(a),
                        attemptCounts.getOrDefault(a.getId(), 0L),
                        scopeIndex.hasGroupTarget(a.getId()),
                        scope == null ? null : scopeIndex.matchedGroupName(a.getId(), scope),
                        scopeIndex.label(a.getId())))
                .toList();
    }

    /** 学生仅可见「已发布」作业（status=1）；草稿/已下线不进入学生列表。 */
    private static boolean isPublished(EduAssignment assignment) {
        return assignment.getStatus() != null && assignment.getStatus() == 1;
    }

    /** 作业发布范围（G2）：空列表表示全课程可见。 */
    @Transactional(readOnly = true)
    public List<AssignmentTargetDTO> listTargets(Long assignmentId) {
        EduAssignment assignment = get(assignmentId);
        courseService.assertCourseManageable(assignment.getCourseId());
        return targetService.listTargets(assignmentId);
    }

    /** 覆盖式写入作业发布范围（G2）；三类目标全空即回到全课程可见。 */
    @Transactional
    public List<AssignmentTargetDTO> replaceTargets(Long assignmentId,
                                                    AssignmentTargetRequest request) {
        EduAssignment assignment = get(assignmentId);
        courseService.assertCourseManageable(assignment.getCourseId());
        return targetService.replaceTargets(assignmentId, assignment.getCourseId(), request);
    }

    /** Controller-facing create operation. */
    @Transactional
    public EduAssignmentDTO create(AssignmentRequest request) {
        EduAssignment assignment = new EduAssignment();
        assignment.setCourseId(request.getCourseId());
        assignment.setTitle(request.getTitle());
        assignment.setDescription(request.getDescription());
        assignment.setTemplatePath(request.getTemplatePath());
        assignment.setCdnAllowlist(PreviewCspPolicy.normalize(request.getCdnAllowlist()));
        assignment.setDeadline(request.getDeadline());
        assignment.setAllowLate(request.getAllowLate());
        assignment.setMaxAttempts(request.getMaxAttempts());
        assignment.setEngineeringMode(request.getEngineeringMode());
        assignment.setStatus(request.getStatus());
        return toDTO(create(assignment));
    }

    /** Controller-facing update operation. */
    @Transactional
    public EduAssignmentDTO update(Long id, AssignmentRequest request) {
        EduAssignment patch = new EduAssignment();
        patch.setTitle(request.getTitle());
        patch.setDescription(request.getDescription());
        patch.setTemplatePath(request.getTemplatePath());
        patch.setCdnAllowlist(request.getCdnAllowlist());
        patch.setDeadline(request.getDeadline());
        patch.setAllowLate(request.getAllowLate());
        patch.setMaxAttempts(request.getMaxAttempts());
        patch.setEngineeringMode(request.getEngineeringMode());
        patch.setStatus(request.getStatus());
        return toDTO(update(id, patch));
    }

    private EduAssignmentDTO toDTO(EduAssignment assignment) {
        return new EduAssignmentDTO(
                assignment.getId(), assignment.getCourseId(), assignment.getTitle(),
                assignment.getDescription(), assignment.getTemplatePath(),
                assignment.getCdnAllowlist(), assignment.getDeadline(),
                assignment.getAllowLate(), assignment.getMaxAttempts(),
                assignment.getEngineeringMode(), assignment.getStatus(),
                assignment.getCreatedBy(), assignment.getCreatedAt());
    }

    @Transactional
    EduAssignment create(EduAssignment assignment) {
        courseService.assertCourseManageable(assignment.getCourseId());
        assignment.setCreatedBy(StpUtil.getLoginIdAsLong());
        if (assignment.getMaxAttempts() == null || assignment.getMaxAttempts() < 1) {
            assignment.setMaxAttempts(3);
        }
        assignmentMapper.insert(assignment);
        return assignment;
    }

    @Transactional
    EduAssignment update(Long id, EduAssignment patch) {
        EduAssignment existing = get(id);
        courseService.assertCourseManageable(existing.getCourseId());
        if (patch.getTitle() != null) {
            existing.setTitle(patch.getTitle());
        }
        if (patch.getDescription() != null) {
            existing.setDescription(patch.getDescription());
        }
        if (patch.getTemplatePath() != null) {
            existing.setTemplatePath(patch.getTemplatePath());
        }
        if (patch.getCdnAllowlist() != null) {
            existing.setCdnAllowlist(PreviewCspPolicy.normalize(patch.getCdnAllowlist()));
        }
        if (patch.getDeadline() != null) {
            existing.setDeadline(patch.getDeadline());
        }
        if (patch.getAllowLate() != null) {
            existing.setAllowLate(patch.getAllowLate());
        }
        if (patch.getMaxAttempts() != null && patch.getMaxAttempts() >= 1) {
            existing.setMaxAttempts(patch.getMaxAttempts());
        }
        if (patch.getStatus() != null) {
            existing.setStatus(patch.getStatus());
        }
        assignmentMapper.updateById(existing);
        return existing;
    }

    @Transactional
    public void delete(Long id) {
        EduAssignment existing = get(id);
        courseService.assertCourseManageable(existing.getCourseId());
        Long used = submissionMapper.selectCount(
                new QueryWrapper<CodeSubmission>().eq("assignment_id", id));
        if (used > 0) {
            // 已有提交的作业不允许物理删除，归档保护提交历史
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "该作业已有 " + used + " 次提交，请改为归档（status=0）");
        }
        assignmentMapper.deleteById(id);
    }

    @Transactional(readOnly = true)
    public Integer status(Long id) {
        return get(id).getStatus();
    }

    @Transactional(readOnly = true)
    EduAssignment get(Long id) {
        EduAssignment assignment = assignmentMapper.selectById(id);
        if (assignment == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "作业不存在");
        }
        return assignment;
    }

    /** 截止状态判定（FR-05-04）：ON_TIME / LATE_ALLOWED / CLOSED。 */
    DeadlineState deadlineState(EduAssignment assignment) {
        if (assignment.getDeadline() == null
                || LocalDateTime.now().isBefore(assignment.getDeadline())) {
            return DeadlineState.ON_TIME;
        }
        return assignment.getAllowLate() != null && assignment.getAllowLate() == 1
                ? DeadlineState.LATE_ALLOWED : DeadlineState.CLOSED;
    }

    public enum DeadlineState {
        /** 未截止。 */
        ON_TIME,
        /** 已截止但允许迟交。 */
        LATE_ALLOWED,
        /** 已截止且不允许迟交。 */
        CLOSED
    }
}
