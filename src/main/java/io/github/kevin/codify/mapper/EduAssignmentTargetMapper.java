package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduAssignmentTarget;
import io.github.kevin.codify.mapper.projection.AssignmentTargetProjection.StudentScopeRow;
import io.github.kevin.codify.mapper.projection.AssignmentTargetProjection.TargetRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 作业发布范围 Mapper（G2）。 */
@Mapper
public interface EduAssignmentTargetMapper extends BaseMapper<EduAssignmentTarget> {

    /** 单个作业的范围记录（附目标显示名）。 */
    List<TargetRow> selectTargets(@Param("assignmentId") Long assignmentId);

    /** 课程下全部作业的范围记录（附目标显示名），列表页单次聚合使用。 */
    List<TargetRow> selectTargetsByCourse(@Param("courseId") Long courseId);

    /** 学生在课程内的班级与小组归属；未选课或未入组时对应字段为空。 */
    StudentScopeRow selectStudentScope(@Param("courseId") Long courseId,
                                       @Param("userId") Long userId);
}
