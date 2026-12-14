package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CourseOrg;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.EduClass;
import io.github.kevin.codify.entity.EduCourse;
import io.github.kevin.codify.entity.EduEnrollment;
import io.github.kevin.codify.entity.EduTeacherCourse;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.CourseOrgMapper;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.EduClassMapper;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduTeacherCourseMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.projection.CourseProjection.ClassRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.CourseRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.EnrollmentRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.ImportUserRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.OrgRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.workspace.PreviewCspPolicy;
import io.github.kevin.codify.web.dto.req.ClassCreateRequest;
import io.github.kevin.codify.web.dto.resp.ClassDTO;
import io.github.kevin.codify.web.dto.req.CourseCreateRequest;
import io.github.kevin.codify.web.dto.resp.CourseDTO;
import io.github.kevin.codify.web.dto.req.CourseUpdateRequest;
import io.github.kevin.codify.web.dto.req.EnrollImportRequest;
import io.github.kevin.codify.web.dto.req.CourseOrgsRequest;
import io.github.kevin.codify.web.dto.resp.EnrollImportResult;
import io.github.kevin.codify.web.dto.resp.EnrollmentDTO;
import io.github.kevin.codify.web.dto.resp.CourseOrgDTO;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 课程组织服务实现。学生按选课、教师按任课取数（SRS 权限矩阵）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CourseServiceImpl implements CourseService {

    /** 平台教学角色码（与 DataInitializer 种子一致）。 */
    public static final String ROLE_TEACHER = "teacher";
    public static final String ROLE_STUDENT = "student";
    private static final String ROLE_SUPER_ADMIN = "super-admin";

    private final EduCourseMapper courseMapper;
    private final EduClassMapper classMapper;
    private final EduEnrollmentMapper enrollmentMapper;
    private final EduTeacherCourseMapper teacherCourseMapper;
    private final CourseOrgMapper courseOrgMapper;
    private final EduAssignmentMapper assignmentMapper;
    private final WorkspaceMapper workspaceMapper;

    @Override
    @Transactional(readOnly = true)
    public List<CourseDTO> listVisibleCourses() {
        Long userId = StpUtil.getLoginIdAsLong();
        boolean superAdmin = StpUtil.hasRole(ROLE_SUPER_ADMIN);
        boolean teacher = StpUtil.hasRole(ROLE_TEACHER);
        boolean student = StpUtil.hasRole(ROLE_STUDENT);
        if (!superAdmin && !teacher && !student) {
            return List.of();
        }
        return courseMapper.selectVisibleCourses(userId, superAdmin).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public CourseDTO create(CourseCreateRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        Long exists = courseMapper.selectCount(new QueryWrapper<EduCourse>().eq("code", request.getCode()));
        if (exists > 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "课程编号已存在：" + request.getCode());
        }
        EduCourse course = new EduCourse();
        course.setCode(request.getCode());
        course.setName(request.getName());
        course.setDescription(request.getDescription());
        course.setTerm(request.getTerm());
        course.setTemplateType(request.getTemplateType() == null
                ? EduCourse.TEMPLATE_VUE : request.getTemplateType());
        course.setIdeMode(request.getIdeMode() == null
                ? EduCourse.IDE_MONACO : request.getIdeMode());
        course.setCdnAllowlist(PreviewCspPolicy.normalize(request.getCdnAllowlist()));
        course.setStatus(1);
        course.setCreatedBy(userId);
        courseMapper.insert(course);

        // 创建者自动任课
        EduTeacherCourse tc = new EduTeacherCourse();
        tc.setCourseId(course.getId());
        tc.setUserId(userId);
        teacherCourseMapper.insert(tc);
        return toDto(courseMapper.selectCourseById(course.getId(), userId,
                StpUtil.hasRole(ROLE_SUPER_ADMIN)));
    }

    @Override
    @Transactional
    public CourseDTO update(Long courseId, CourseUpdateRequest request) {
        assertCourseManageable(courseId);
        EduCourse course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "课程不存在");
        }
        if (request.getName() != null) {
            course.setName(request.getName());
        }
        if (request.getDescription() != null) {
            course.setDescription(request.getDescription());
        }
        if (request.getTerm() != null) {
            course.setTerm(request.getTerm());
        }
        if (request.getTemplateType() != null) {
            course.setTemplateType(request.getTemplateType());
        }
        if (request.getIdeMode() != null) {
            course.setIdeMode(request.getIdeMode());
        }
        if (request.getCdnAllowlist() != null) {
            course.setCdnAllowlist(PreviewCspPolicy.normalize(request.getCdnAllowlist()));
        }
        if (request.getPreviewBase() != null) {
            course.setPreviewBase(request.getPreviewBase().isBlank() ? null : request.getPreviewBase());
        }
        if (request.getStatus() != null) {
            course.setStatus(request.getStatus());
        }
        courseMapper.updateById(course);
        return toDto(courseMapper.selectCourseById(courseId, StpUtil.getLoginIdAsLong(),
                StpUtil.hasRole(ROLE_SUPER_ADMIN)));
    }

    @Override
    @Transactional
    public void delete(Long courseId) {
        assertCourseManageable(courseId);
        if (workspaceMapper.selectCount(new QueryWrapper<Workspace>().eq("course_id", courseId)) > 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "课程仍有工作区，请先处理后再删除");
        }
        if (assignmentMapper.selectCount(new QueryWrapper<EduAssignment>().eq("course_id", courseId)) > 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "课程仍有作业或考试，请先处理后再删除");
        }
        courseOrgMapper.delete(new QueryWrapper<CourseOrg>().eq("course_id", courseId));
        courseMapper.deleteById(courseId);
        classMapper.delete(new QueryWrapper<EduClass>().eq("course_id", courseId));
        enrollmentMapper.delete(new QueryWrapper<EduEnrollment>().eq("course_id", courseId));
        teacherCourseMapper.delete(new QueryWrapper<EduTeacherCourse>().eq("course_id", courseId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClassDTO> listClasses(Long courseId) {
        assertCourseManageable(courseId);
        return classMapper.selectClassSummaries(courseId).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public ClassDTO addClass(Long courseId, ClassCreateRequest request) {
        assertCourseManageable(courseId);
        EduClass ec = new EduClass();
        ec.setCourseId(courseId);
        ec.setName(request.getName());
        ec.setTerm(request.getTerm());
        classMapper.insert(ec);
        ClassDTO dto = new ClassDTO();
        dto.setId(ec.getId());
        dto.setCourseId(ec.getCourseId());
        dto.setName(ec.getName());
        dto.setTerm(ec.getTerm());
        dto.setStudentCount(0L);
        dto.setCreatedAt(ec.getCreatedAt());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EnrollmentDTO> listEnrollments(Long courseId) {
        assertCourseManageable(courseId);
        return enrollmentMapper.selectEnrollmentRows(courseId).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public EnrollImportResult importEnrollments(Long courseId, EnrollImportRequest request) {
        assertCourseManageable(courseId);
        if (request.getClassId() != null && classMapper.selectCount(new QueryWrapper<EduClass>()
                .eq("id", request.getClassId()).eq("course_id", courseId)) == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "班级不属于该课程");
        }
        List<String> usernames = request.getUsernames() == null ? List.of() : request.getUsernames();
        Set<String> uniqueUsernames = new LinkedHashSet<>();
        for (String raw : usernames) {
            String username = raw == null ? "" : raw.trim();
            if (!username.isEmpty()) {
                uniqueUsernames.add(username);
            }
        }
        Map<String, ImportUserRow> users = new LinkedHashMap<>();
        if (!uniqueUsernames.isEmpty()) {
            for (ImportUserRow row : enrollmentMapper.selectImportUsers(courseId,
                    List.copyOf(uniqueUsernames))) {
                users.put(row.getRequestedUsername(), row);
            }
        }
        List<String> notFound = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        Set<Long> importedUserIds = new HashSet<>();
        int imported = 0;
        for (String raw : usernames) {
            String username = raw == null ? "" : raw.trim();
            if (username.isEmpty()) {
                continue;
            }
            ImportUserRow user = users.get(username);
            if (user == null || user.getId() == null) {
                if (!notFound.contains(username)) {
                    notFound.add(username);
                }
                continue;
            }
            if (Boolean.TRUE.equals(user.getAlreadyEnrolled())
                    || !importedUserIds.add(user.getId())) {
                skipped.add(username);
                continue;
            }
            EduEnrollment enrollment = new EduEnrollment();
            enrollment.setCourseId(courseId);
            enrollment.setClassId(request.getClassId());
            enrollment.setUserId(user.getId());
            enrollment.setEnrolledAt(java.time.LocalDateTime.now());
            enrollmentMapper.insert(enrollment);
            imported++;
        }
        EnrollImportResult result = new EnrollImportResult();
        result.setImported(imported);
        result.setNotFound(notFound);
        result.setSkipped(skipped);
        return result;
    }

    @Override
    @Transactional
    public void removeEnrollment(Long courseId, Long enrollmentId) {
        assertCourseManageable(courseId);
        EduEnrollment enrollment = enrollmentMapper.selectById(enrollmentId);
        if (enrollment == null || !enrollment.getCourseId().equals(courseId)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "选课关系不存在");
        }
        enrollmentMapper.deleteById(enrollmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CourseOrgDTO> listCourseOrgs(Long courseId) {
        assertCourseManageable(courseId);
        return courseOrgMapper.selectOrgsByCourse(courseId).stream().map(row -> {
            CourseOrgDTO dto = new CourseOrgDTO();
            dto.setOrgId(row.getOrgId());
            dto.setOrgName(row.getOrgName());
            dto.setOrgCode(row.getOrgCode());
            dto.setMemberCount(row.getMemberCount());
            return dto;
        }).toList();
    }

    @Override
    @Transactional
    public int setCourseOrgs(Long courseId, CourseOrgsRequest request) {
        assertCourseManageable(courseId);
        // 去重、去空
        Set<Long> desired = new LinkedHashSet<>();
        if (request.getOrgIds() != null) {
            for (Long orgId : request.getOrgIds()) {
                if (orgId != null) {
                    desired.add(orgId);
                }
            }
        }
        List<Long> current = courseOrgMapper.selectOrgIdsByCourse(courseId);
        Set<Long> currentSet = new HashSet<>(current);

        // 移除不再关联的组织关系（不删除已产生的选课记录）
        for (Long oldOrgId : current) {
            if (!desired.contains(oldOrgId)) {
                courseOrgMapper.delete(new QueryWrapper<CourseOrg>()
                        .eq("course_id", courseId).eq("org_id", oldOrgId));
            }
        }
        // 新增组织关系
        for (Long orgId : desired) {
            if (!currentSet.contains(orgId)) {
                CourseOrg link = new CourseOrg();
                link.setCourseId(courseId);
                link.setOrgId(orgId);
                link.setCreatedAt(java.time.LocalDateTime.now());
                courseOrgMapper.insert(link);
            }
        }

        // 把全部关联组织的启用用户写入选课表（INSERT IGNORE 依赖唯一键去重，重复关联不产生新记录）
        if (desired.isEmpty()) {
            return 0;
        }
        List<Long> userIds = enrollmentMapper.selectUserIdsByOrgs(List.copyOf(desired));
        if (userIds == null || userIds.isEmpty()) {
            return 0;
        }
        return enrollmentMapper.insertIgnoreEnrollments(courseId, userIds);
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCourseAccess(Long courseId) {
        Long userId = StpUtil.getLoginIdAsLong();
        long visible = courseMapper.countVisibleCourse(courseId, userId,
                StpUtil.hasRole(ROLE_SUPER_ADMIN));
        if (visible == 0) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该课程");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCourseManageable(Long courseId) {
        if (!isCourseManageable(courseId)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权管理该课程（仅任课教师或超级管理员）");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isCourseManageable(Long courseId) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (StpUtil.hasRole(ROLE_SUPER_ADMIN)) {
            return true;
        }
        if (StpUtil.hasRole(ROLE_TEACHER)) {
            Long taught = teacherCourseMapper.selectCount(new QueryWrapper<EduTeacherCourse>()
                    .eq("course_id", courseId).eq("user_id", userId));
            return taught != null && taught > 0;
        }
        return false;
    }

    private CourseDTO toDto(CourseRow row) {
        CourseDTO dto = new CourseDTO();
        dto.setId(row.getId());
        dto.setCode(row.getCode());
        dto.setName(row.getName());
        dto.setDescription(row.getDescription());
        dto.setTerm(row.getTerm());
        dto.setTemplateType(row.getTemplateType());
        dto.setIdeMode(row.getIdeMode() == null
                ? EduCourse.IDE_MONACO : row.getIdeMode());
        dto.setStatus(row.getStatus());
        dto.setStudentCount(row.getStudentCount());
        dto.setClassCount(row.getClassCount());
        dto.setCreatedAt(row.getCreatedAt());
        dto.setTeaching(row.getTeaching());
        dto.setLearning(row.getLearning());
        return dto;
    }

    private ClassDTO toDto(ClassRow row) {
        ClassDTO dto = new ClassDTO();
        dto.setId(row.getId());
        dto.setCourseId(row.getCourseId());
        dto.setName(row.getName());
        dto.setTerm(row.getTerm());
        dto.setStudentCount(row.getStudentCount());
        dto.setCreatedAt(row.getCreatedAt());
        return dto;
    }

    private EnrollmentDTO toDto(EnrollmentRow row) {
        EnrollmentDTO dto = new EnrollmentDTO();
        dto.setId(row.getId());
        dto.setUserId(row.getUserId());
        dto.setUsername(row.getUsername());
        dto.setNickname(row.getNickname());
        dto.setClassId(row.getClassId());
        dto.setClassName(row.getClassName());
        dto.setEnrolledAt(row.getEnrolledAt());
        return dto;
    }
}
