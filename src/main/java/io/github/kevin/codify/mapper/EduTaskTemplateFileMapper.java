package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduTaskTemplateFile;
import io.github.kevin.codify.mapper.projection.TaskTemplateProjection.FileMetaRow;
import io.github.kevin.codify.mapper.projection.TaskTemplateProjection.SeedRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 作业 / 上机题模板文件 Mapper。 */
@Mapper
public interface EduTaskTemplateFileMapper extends BaseMapper<EduTaskTemplateFile> {

    /** 文件元数据（不取 content 列，避免列表接口拖全量字节）。 */
    List<FileMetaRow> selectMetadata(@Param("templateId") Long templateId);

    /** 按对象取启用模板的全部文件（工作区播种用）。 */
    List<SeedRow> selectSeedFiles(@Param("ownerType") String ownerType, @Param("ownerId") Long ownerId);

    /** 汇总回写文件数与总字节，避免计数与文件表漂移。 */
    int refreshCounters(@Param("templateId") Long templateId);
}
