package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.QuickCommand;
import io.github.kevin.shellforge.web.dto.QuickCommandCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 快速命令 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>id / 审计字段由 Service / 框架处理。实体独有字段需显式 ignore，避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface QuickCommandConvertMapper {

    /** 实体 → DTO。 */
    QuickCommandDTO toDTO(QuickCommand command);

    /** 创建请求 → 实体。id / 审计字段由 Service / 框架处理。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    QuickCommand toEntity(QuickCommandCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(QuickCommandUpdateRequest request, @MappingTarget QuickCommand command);
}
