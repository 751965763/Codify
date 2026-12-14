package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduGroupGrade;
import io.github.kevin.codify.mapper.projection.GroupGradeProjection.GroupGradeMemberRow;
import io.github.kevin.codify.mapper.projection.GroupGradeProjection.GroupGradeRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 作业小组评分 Mapper（G3）。 */
@Mapper
public interface EduGroupGradeMapper extends BaseMapper<EduGroupGrade> {

    /** 课程下各小组在该作业的小组分（无评分的小组分值留空）。 */
    List<GroupGradeRow> selectGradeRows(@Param("assignmentId") Long assignmentId,
                                        @Param("courseId") Long courseId);

    /** 课程下各小组成员在该作业的「最新一次」提交与分数来源。 */
    List<GroupGradeMemberRow> selectMemberRows(@Param("assignmentId") Long assignmentId,
                                               @Param("courseId") Long courseId);
}
