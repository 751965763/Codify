package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduClass;
import io.github.kevin.codify.mapper.projection.CourseProjection.ClassRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 班级 Mapper。 */
@Mapper
public interface EduClassMapper extends BaseMapper<EduClass> {

    List<ClassRow> selectClassSummaries(@Param("courseId") Long courseId);
}
