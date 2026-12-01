package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduCourseTemplateFile;
import io.github.kevin.codify.mapper.projection.CourseTemplateProjection.FileMetaRow;
import io.github.kevin.codify.mapper.projection.CourseTemplateProjection.SeedRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 课程案例模板文件 Mapper。 */
@Mapper
public interface EduCourseTemplateFileMapper extends BaseMapper<EduCourseTemplateFile> {

    /** 文件元数据（不取 content 列，避免列表接口拖全量字节）。 */
    List<FileMetaRow> selectMetadata(@Param("templateId") Long templateId);

    /** 按课程取启用模板的全部文件（工作区首次进入播种用）。 */
    List<SeedRow> selectSeedFiles(@Param("courseId") Long courseId);

    /** 汇总回写文件数与总字节，避免计数与文件表漂移。 */
    int refreshCounters(@Param("templateId") Long templateId);
}
