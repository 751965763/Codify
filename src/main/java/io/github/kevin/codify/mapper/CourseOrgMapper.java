package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.CourseOrg;
import io.github.kevin.codify.web.dto.resp.CourseOrgDTO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 课程-组织关联 Mapper。 */
@Mapper
public interface CourseOrgMapper extends BaseMapper<CourseOrg> {

    /** 课程已关联的组织ID列表。 */
    @Select("SELECT org_id FROM course_org WHERE course_id = #{courseId} ORDER BY org_id")
    List<Long> selectOrgIdsByCourse(@Param("courseId") Long courseId);

    /** 课程已关联组织详情（含成员数）。 */
    @Select("""
            SELECT o.id AS orgId, o.name AS orgName, o.code AS orgCode,
                   (SELECT COUNT(*) FROM `user` u WHERE u.org_id = o.id AND u.status = 1) AS memberCount
            FROM course_org co
            JOIN organization o ON o.id = co.org_id
            WHERE co.course_id = #{courseId}
            ORDER BY o.id
            """)
    List<CourseOrgDTO> selectOrgsByCourse(@Param("courseId") Long courseId);
}
