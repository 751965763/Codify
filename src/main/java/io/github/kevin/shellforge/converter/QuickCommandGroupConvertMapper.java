package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.QuickCommandGroup;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 快速命令分组 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>userId 由 Service 注入；id / 审计字段由 Service / 框架处理。实体独有字段需显式 ignore，
 * 避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface QuickCommandGroupConvertMapper {

    /** 实体 → DTO。 */
    QuickCommandGroupDTO toDTO(QuickCommandGroup group);

    /** 创建请求 → 实体。id / userId / 审计字段由 Service / 框架处理。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    QuickCommandGroup toEntity(QuickCommandGroupCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(QuickCommandGroupUpdateRequest request, @MappingTarget QuickCommandGroup group);
}
