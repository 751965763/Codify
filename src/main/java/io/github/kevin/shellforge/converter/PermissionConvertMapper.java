package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.Permission;
import io.github.kevin.shellforge.web.dto.PermissionCreateRequest;
import io.github.kevin.shellforge.web.dto.PermissionDTO;
import io.github.kevin.shellforge.web.dto.PermissionUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 权限 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>menuName 为冗余展示字段，由 Service 批量回填，此处忽略；children 已废弃（V8 三级树拆分），
 * 此处忽略。type 在更新时不可变，applyUpdate 忽略。实体独有字段需显式 ignore，
 * 避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface PermissionConvertMapper {

    /** 实体 → DTO。menuName / children 由 Service 处理，此处忽略。 */
    @Mapping(target = "menuName", ignore = true)
    @Mapping(target = "children", ignore = true)
    PermissionDTO toDTO(Permission permission);

    /** 创建请求 → 实体。id / 审计字段由 Service / 框架处理。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Permission toEntity(PermissionCreateRequest request);

    /**
     * 更新请求合并到已有实体。type 不可变（忽略）；其余非空字段覆盖。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "type", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(PermissionUpdateRequest request, @MappingTarget Permission permission);
}
