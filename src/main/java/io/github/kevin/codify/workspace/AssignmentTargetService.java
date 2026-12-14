package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduAssignmentTarget;
import io.github.kevin.codify.entity.EduClass;
import io.github.kevin.codify.entity.EduGroup;
import io.github.kevin.codify.mapper.EduAssignmentTargetMapper;
import io.github.kevin.codify.mapper.EduClassMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduGroupMapper;
import io.github.kevin.codify.mapper.projection.AssignmentTargetProjection.StudentScopeRow;
import io.github.kevin.codify.mapper.projection.AssignmentTargetProjection.TargetRow;
import io.github.kevin.codify.web.dto.req.AssignmentTargetRequest;
import io.github.kevin.codify.web.dto.resp.AssignmentTargetDTO;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 作业发布范围服务（G2）。
 *
 * <p>口径（与 V1.2 计划一致）：无范围记录 = 全课程可见，兼容存量作业；
 * 有记录时学生须命中班级、小组或学生三者之一才可见并可提交。
 * 小组只作为发布与评分维度，不共享工作区，因此这里不涉及任何工作区授权。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssignmentTargetService {

    /** 单条作业允许的范围记录上限，避免一次请求写入过多行。 */
    private static final int MAX_TARGETS = 500;

    private final EduAssignmentTargetMapper targetMapper;
    private final EduClassMapper classMapper;
    private final EduGroupMapper groupMapper;
    private final EduEnrollmentMapper enrollmentMapper;

    /** 学生在课程内的归属：班级、小组（未选课或未入组时字段为空）。 */
    public record StudentScope(Long userId, Long classId, Long groupId, String groupName) {

        public static StudentScope ungrouped(Long userId) {
            return new StudentScope(userId, null, null, null);
        }
    }

    /** 课程下全部作业的范围索引（列表页单次查询，避免逐条作业查库）。 */
    public record CourseScopeIndex(Map<Long, List<AssignmentTargetDTO>> targetsByAssignment) {

        /** 无任何范围记录视为全课程可见（存量作业兼容口径）。 */
        public boolean isVisible(Long assignmentId, StudentScope scope) {
            List<AssignmentTargetDTO> targets = targetsByAssignment.get(assignmentId);
            if (targets == null || targets.isEmpty()) {
                return true;
            }
            return targets.stream().anyMatch(target -> matches(target, scope));
        }

        /** 该作业是否按小组发布（学生端「小组作业」标识）。 */
        public boolean hasGroupTarget(Long assignmentId) {
            return targetsOf(assignmentId).stream()
                    .anyMatch(target -> EduAssignmentTarget.TYPE_GROUP.equals(target.targetType()));
        }

        /** 学生命中的小组名；未命中小组范围时为空。 */
        public String matchedGroupName(Long assignmentId, StudentScope scope) {
            if (scope == null || scope.groupId() == null) {
                return null;
            }
            boolean matched = targetsOf(assignmentId).stream()
                    .anyMatch(target -> EduAssignmentTarget.TYPE_GROUP.equals(target.targetType())
                            && scope.groupId().equals(target.targetId()));
            return matched ? scope.groupName() : null;
        }

        /** 范围摘要：全课程 / 3 个班级、2 个小组、5 名学生。 */
        public String label(Long assignmentId) {
            List<AssignmentTargetDTO> targets = targetsOf(assignmentId);
            if (targets.isEmpty()) {
                return "全部课程";
            }
            int classes = 0;
            int groups = 0;
            int students = 0;
            for (AssignmentTargetDTO target : targets) {
                switch (target.targetType()) {
                    case EduAssignmentTarget.TYPE_CLASS -> classes++;
                    case EduAssignmentTarget.TYPE_GROUP -> groups++;
                    case EduAssignmentTarget.TYPE_STUDENT -> students++;
                    default -> log.debug("未知发布范围类型 {}", target.targetType());
                }
            }
            List<String> parts = new ArrayList<>();
            if (classes > 0) {
                parts.add(classes + " 个班级");
            }
            if (groups > 0) {
                parts.add(groups + " 个小组");
            }
            if (students > 0) {
                parts.add(students + " 名学生");
            }
            return String.join("、", parts);
        }

        private List<AssignmentTargetDTO> targetsOf(Long assignmentId) {
            return targetsByAssignment.getOrDefault(assignmentId, List.of());
        }

        private boolean matches(AssignmentTargetDTO target, StudentScope scope) {
            if (scope == null) {
                return false;
            }
            return switch (target.targetType()) {
                case EduAssignmentTarget.TYPE_CLASS ->
                        scope.classId() != null && scope.classId().equals(target.targetId());
                case EduAssignmentTarget.TYPE_GROUP ->
                        scope.groupId() != null && scope.groupId().equals(target.targetId());
                case EduAssignmentTarget.TYPE_STUDENT ->
                        Objects.equals(scope.userId(), target.targetId());
                default -> false;
            };
        }
    }

    /** 作业的发布范围（含显示名）；空列表表示全课程可见。 */
    @Transactional(readOnly = true)
    public List<AssignmentTargetDTO> listTargets(Long assignmentId) {
        return targetMapper.selectTargets(assignmentId).stream().map(this::toDto).toList();
    }

    /**
     * 覆盖式写入发布范围：三类目标全空时删除全部记录，回到「全课程可见」。
     *
     * @param courseId 作业所属课程，用于校验目标归属
     */
    @Transactional
    public List<AssignmentTargetDTO> replaceTargets(Long assignmentId, Long courseId,
                                                    AssignmentTargetRequest request) {
        Set<Long> classIds = distinct(request == null ? null : request.getClassIds());
        Set<Long> groupIds = distinct(request == null ? null : request.getGroupIds());
        Set<Long> studentIds = distinct(request == null ? null : request.getStudentIds());
        if (classIds.size() + groupIds.size() + studentIds.size() > MAX_TARGETS) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "发布范围合计不超过 " + MAX_TARGETS + " 项");
        }
        assertClassesInCourse(courseId, classIds);
        assertGroupsInCourse(courseId, groupIds);
        assertStudentsEnrolled(courseId, studentIds);

        targetMapper.delete(new QueryWrapper<EduAssignmentTarget>()
                .eq("assignment_id", assignmentId));
        int inserted = 0;
        inserted += insertTargets(assignmentId, EduAssignmentTarget.TYPE_CLASS, classIds);
        inserted += insertTargets(assignmentId, EduAssignmentTarget.TYPE_GROUP, groupIds);
        inserted += insertTargets(assignmentId, EduAssignmentTarget.TYPE_STUDENT, studentIds);
        log.info("作业发布范围已更新 assignmentId={} courseId={} targets={}",
                assignmentId, courseId, inserted);
        return listTargets(assignmentId);
    }

    /** 课程下全部作业的范围索引（教师列表范围摘要、学生列表可见性过滤共用）。 */
    @Transactional(readOnly = true)
    public CourseScopeIndex indexCourse(Long courseId) {
        Map<Long, List<AssignmentTargetDTO>> grouped = new LinkedHashMap<>();
        for (TargetRow row : targetMapper.selectTargetsByCourse(courseId)) {
            grouped.computeIfAbsent(row.getAssignmentId(), key -> new ArrayList<>()).add(toDto(row));
        }
        return new CourseScopeIndex(grouped);
    }

    /** 学生在课程内的班级与小组归属。 */
    @Transactional(readOnly = true)
    public StudentScope studentScope(Long courseId, Long userId) {
        StudentScopeRow row = targetMapper.selectStudentScope(courseId, userId);
        if (row == null) {
            return StudentScope.ungrouped(userId);
        }
        return new StudentScope(userId, row.getClassId(), row.getGroupId(), row.getGroupName());
    }

    /** 提交前校验：不在发布范围内直接拒绝，避免绕过列表可见性。 */
    public void assertSubmissionAllowed(Long assignmentId, CourseScopeIndex index,
                                       StudentScope scope) {
        if (!index.isVisible(assignmentId, scope)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "该作业仅面向指定班级、小组或学生发布，你不在发布范围内");
        }
    }

    // ------------------------------------------------------------------ 内部工具

    private int insertTargets(Long assignmentId, String targetType, Set<Long> targetIds) {
        int count = 0;
        for (Long targetId : targetIds) {
            EduAssignmentTarget target = new EduAssignmentTarget();
            target.setAssignmentId(assignmentId);
            target.setTargetType(targetType);
            target.setTargetId(targetId);
            targetMapper.insert(target);
            count++;
        }
        return count;
    }

    private Set<Long> distinct(List<Long> values) {
        Set<Long> ids = new LinkedHashSet<>();
        if (values != null) {
            for (Long value : values) {
                if (value != null) {
                    ids.add(value);
                }
            }
        }
        return ids;
    }

    private void assertClassesInCourse(Long courseId, Set<Long> classIds) {
        if (classIds.isEmpty()) {
            return;
        }
        Long matched = classMapper.selectCount(new QueryWrapper<EduClass>()
                .eq("course_id", courseId).in("id", classIds));
        if (matched == null || matched < classIds.size()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "所选班级不属于该课程");
        }
    }

    private void assertGroupsInCourse(Long courseId, Set<Long> groupIds) {
        if (groupIds.isEmpty()) {
            return;
        }
        Long matched = groupMapper.selectCount(new QueryWrapper<EduGroup>()
                .eq("course_id", courseId).in("id", groupIds));
        if (matched == null || matched < groupIds.size()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "所选小组不属于该课程");
        }
    }

    private void assertStudentsEnrolled(Long courseId, Set<Long> studentIds) {
        if (studentIds.isEmpty()) {
            return;
        }
        Set<Long> enrolled = new LinkedHashSet<>(
                enrollmentMapper.selectEnrolledUserIds(courseId, List.copyOf(studentIds)));
        if (enrolled.size() < studentIds.size()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "所选学生未选修该课程");
        }
    }

    private AssignmentTargetDTO toDto(TargetRow row) {
        return new AssignmentTargetDTO(row.getTargetType(), row.getTargetId(), row.getTargetName());
    }
}
