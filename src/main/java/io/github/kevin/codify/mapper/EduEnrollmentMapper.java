package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduEnrollment;
import io.github.kevin.codify.mapper.projection.CourseProjection.EnrollmentRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.ImportUserRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 选课关系 Mapper。 */
@Mapper
public interface EduEnrollmentMapper extends BaseMapper<EduEnrollment> {

    List<EnrollmentRow> selectEnrollmentRows(@Param("courseId") Long courseId);

    List<ImportUserRow> selectImportUsers(@Param("courseId") Long courseId,
                                          @Param("usernames") List<String> usernames);

    /** 按组织集合查询用户ID（去重）。 */
    List<Long> selectUserIdsByOrgs(@Param("orgIds") List<Long> orgIds);

    /** 给定用户中，已选该课程的用户ID（用于小组成员校验）。 */
    List<Long> selectEnrolledUserIds(@Param("courseId") Long courseId,
                                     @Param("userIds") List<Long> userIds);

    /** 批量把组织用户写入选课表（IGNORE 去重），返回实际新增行数。 */
    int insertIgnoreEnrollments(@Param("courseId") Long courseId,
                                @Param("classId") Long classId,
                                @Param("userIds") List<Long> userIds);

    /**
     * 把课程内尚未编班（class_id 为空）的选课记录编入指定班级，返回受影响行数。
     * 已有班级的学生不受影响，避免覆盖手工导入或此前已编班的结果。
     */
    int assignUnassignedToClass(@Param("courseId") Long courseId,
                                @Param("classId") Long classId);

    /** 移除某课程下、指定组织用户但不属于任何仍关联组织/手工选课的选择关系。 */
    int deleteEnrollmentsByCourseAndUsers(@Param("courseId") Long courseId,
                                          @Param("userIds") List<Long> userIds);
}
