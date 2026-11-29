package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduTeacherCourse;
import org.apache.ibatis.annotations.Mapper;

/** 教师任课关系 Mapper。 */
@Mapper
public interface EduTeacherCourseMapper extends BaseMapper<EduTeacherCourse> {
}
