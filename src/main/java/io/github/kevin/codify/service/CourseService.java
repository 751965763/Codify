package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.ClassCreateRequest;
import io.github.kevin.codify.web.dto.req.ClassUpdateRequest;
import io.github.kevin.codify.web.dto.resp.ClassDTO;
import io.github.kevin.codify.web.dto.req.CourseCreateRequest;
import io.github.kevin.codify.web.dto.resp.CourseDTO;
import io.github.kevin.codify.web.dto.req.CourseUpdateRequest;
import io.github.kevin.codify.web.dto.req.EnrollImportRequest;
import io.github.kevin.codify.web.dto.req.CourseOrgsRequest;
import io.github.kevin.codify.web.dto.resp.EnrollImportResult;
import io.github.kevin.codify.web.dto.resp.EnrollmentDTO;
import io.github.kevin.codify.web.dto.resp.CourseOrgDTO;
import java.util.List;

/**
 * 课程组织服务（Sprint 1：课程 / 班级 / 选课 / 任课）。
 *
 * <p>数据范围（SRS 权限矩阵）：学生看本人选课，教师看本人任课，
 * super-admin 看全部；多角色并集。
 */
public interface CourseService {

    /** 当前登录用户可见的课程列表。 */
    List<CourseDTO> listVisibleCourses();

    /** 创建课程（创建者自动成为任课教师）。 */
    CourseDTO create(CourseCreateRequest request);

    /** 更新课程（仅任课教师或 super-admin）。 */
    CourseDTO update(Long courseId, CourseUpdateRequest request);

    /** 归档/删除课程（仅任课教师或 super-admin）。 */
    void delete(Long courseId);

    /** 课程班级列表。 */
    List<ClassDTO> listClasses(Long courseId);

    /** 新增班级。 */
    ClassDTO addClass(Long courseId, ClassCreateRequest request);

    /** 修改班级名称与学期（仅任课教师或 super-admin）。 */
    ClassDTO updateClass(Long courseId, Long classId, ClassUpdateRequest request);

    /**
     * 删除班级（仅任课教师或 super-admin）。
     *
     * <p>班内学生的选课关系保留，仅解除班级归属（class_id 置空）；同班小组转为课程内跨班分组。
     * 已被作业发布范围引用的班级拒绝删除，避免学生静默失去作业可见性。
     */
    void deleteClass(Long courseId, Long classId);

    /** 课程选课名单。 */
    List<EnrollmentDTO> listEnrollments(Long courseId);

    /** 批量导入选课名单。 */
    EnrollImportResult importEnrollments(Long courseId, EnrollImportRequest request);

    /** 移除选课关系。 */
    void removeEnrollment(Long courseId, Long enrollmentId);

    /** 课程已关联的组织列表（含成员数）。 */
    List<CourseOrgDTO> listCourseOrgs(Long courseId);

    /**
     * 全量设置课程关联组织。新增组织的用户自动写入选课表成为学生；
     * 移除组织不会删除已产生的选课记录（避免误伤已编班/手工导入学生）。
     *
     * <p>请求带 classId 时，同步把课程内尚未编班的学生编入该班级，
     * 用于修复「组织关联后班级人数为 0」的历史数据。
     *
     * @return 本次新增成为学生的用户数
     */
    int setCourseOrgs(Long courseId, CourseOrgsRequest request);

    /** 校验当前用户可访问该课程（本人选课、任课或 super-admin），否则抛业务异常。 */
    void assertCourseAccess(Long courseId);

    /** 校验当前用户可管理该课程（任课教师或 super-admin），否则抛业务异常。 */
    void assertCourseManageable(Long courseId);

    /** 当前用户是否可管理该课程（任课教师或 super-admin）；用于按角色分流，不抛异常。 */
    boolean isCourseManageable(Long courseId);
}
