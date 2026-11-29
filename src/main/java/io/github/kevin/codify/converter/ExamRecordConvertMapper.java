package io.github.kevin.codify.converter;

import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 上机练习记录 实体 → DTO 的 MapStruct 映射。
 *
 * <p>仅映射实体派生字段；enrichment 字段（题目标题/名称、用户昵称/组织名、主机名/IP、
 * 展示分）由 Service 层关联查询或按业务规则补充，此处忽略。实体独有的 {@code aiScore} /
 * {@code aiScoreDetail} 在 DTO 无对应字段，通过共享配置的 {@code unmappedSourcePolicy = IGNORE}
 * 整体忽略，避免告警。
 */
@Mapper(config = BaseMapperConfig.class)
public interface ExamRecordConvertMapper {

    /** 实体 → DTO：映射实体派生字段，关联查询与展示分由 Service 补充。 */
    @Mapping(target = "questionTitle", ignore = true)
    @Mapping(target = "questionName", ignore = true)
    @Mapping(target = "username", ignore = true)
    @Mapping(target = "userRealName", ignore = true)
    @Mapping(target = "orgName", ignore = true)
    @Mapping(target = "hostName", ignore = true)
    @Mapping(target = "hostIp", ignore = true)
    @Mapping(target = "displayScore", ignore = true)
    ExamRecordDTO toDTO(ExamRecord record);
}
