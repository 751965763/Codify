package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.ExamRecord;
import io.github.kevin.shellforge.web.dto.ExamRecordDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

/**
 * 上机练习记录 实体 → DTO 的 MapStruct 映射。
 *
 * <p>仅映射实体派生字段；enrichment 字段（题目标题/名称、用户名、主机名/IP）由 Service 层
 * 关联查询后补充，此处忽略。实体独有的 {@code aiScore} / {@code aiScoreDetail} 在 DTO 无对应字段，
 * 通过 {@code unmappedSourcePolicy = IGNORE} 整体忽略，避免告警。
 */
@Mapper(componentModel = "spring", unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface ExamRecordConvertMapper {

    /** 实体 → DTO：映射实体派生字段。 */
    @Mapping(target = "questionTitle", ignore = true)
    @Mapping(target = "questionName", ignore = true)
    @Mapping(target = "username", ignore = true)
    @Mapping(target = "hostName", ignore = true)
    @Mapping(target = "hostIp", ignore = true)
    ExamRecordDTO toDTO(ExamRecord record);
}
