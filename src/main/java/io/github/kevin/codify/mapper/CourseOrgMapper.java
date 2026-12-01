package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.CourseOrg;
import io.github.kevin.codify.mapper.projection.CourseProjection.OrgRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 课程-组织关联 Mapper。 */
@Mapper
public interface CourseOrgMapper extends BaseMapper<CourseOrg> {

    /** 课程已关联的组织ID列表。 */
    List<Long> selectOrgIdsByCourse(@Param("courseId") Long courseId);

    /** 课程已关联组织详情（含成员数）。 */
    List<OrgRow> selectOrgsByCourse(@Param("courseId") Long courseId);
}
