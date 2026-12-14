package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduGroup;
import io.github.kevin.codify.mapper.projection.StudentGroupProjection.GroupRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 学生小组 Mapper。 */
@Mapper
public interface EduGroupMapper extends BaseMapper<EduGroup> {

    /** 课程下小组列表（含组长名称与成员数，单次 SQL 聚合）。 */
    List<GroupRow> selectGroupSummaries(@Param("courseId") Long courseId);

    /** 单个小组汇总（含组长名称与成员数）；新建/更新后回填响应使用。 */
    GroupRow selectGroupSummary(@Param("groupId") Long groupId);

    /** 该小组已被作业发布范围引用的条数（G2 使用，删除前校验）。 */
    Long countAssignmentTargets(@Param("groupId") Long groupId);

    /** 该小组已有的作业评分条数（G3 使用，删除前校验）。 */
    Long countGroupGrades(@Param("groupId") Long groupId);
}
