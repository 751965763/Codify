package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduCourse;
import io.github.kevin.codify.mapper.projection.CourseProjection.CourseRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 课程 Mapper。 */
@Mapper
public interface EduCourseMapper extends BaseMapper<EduCourse> {

    List<CourseRow> selectVisibleCourses(@Param("userId") Long userId,
                                         @Param("superAdmin") boolean superAdmin);

    CourseRow selectCourseById(@Param("courseId") Long courseId,
                               @Param("userId") Long userId,
                               @Param("superAdmin") boolean superAdmin);

    long countVisibleCourse(@Param("courseId") Long courseId,
                            @Param("userId") Long userId,
                            @Param("superAdmin") boolean superAdmin);
}
