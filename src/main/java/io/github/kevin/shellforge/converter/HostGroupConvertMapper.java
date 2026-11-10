package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.HostGroup;
import io.github.kevin.shellforge.web.dto.HostGroupCreateRequest;
import io.github.kevin.shellforge.web.dto.HostGroupDTO;
import io.github.kevin.shellforge.web.dto.HostGroupUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 主机分组 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>children 由 Service 构建树时填充；userId 由 Service 注入；审计字段由框架处理。
 * 实体独有字段需显式 ignore，避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface HostGroupConvertMapper {

    /** 实体 → DTO。children 由 Service 在 tree() 中填充，此处忽略。 */
    @Mapping(target = "children", ignore = true)
    HostGroupDTO toDTO(HostGroup group);

    /** 创建请求 → 实体。id / userId / 审计字段由 Service / 框架处理。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    HostGroup toEntity(HostGroupCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(HostGroupUpdateRequest request, @MappingTarget HostGroup group);
}
