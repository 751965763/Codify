package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.SysMenu;
import io.github.kevin.shellforge.web.dto.SysMenuCreateRequest;
import io.github.kevin.shellforge.web.dto.SysMenuDTO;
import io.github.kevin.shellforge.web.dto.SysMenuUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 菜单 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>children / buttons 由 Service 在 tree() 中填充；parentId 在创建时由 Service 按节点类型分支处理；
 * id / 审计字段由 Service / 框架处理。实体独有字段需显式 ignore，避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface SysMenuConvertMapper {

    /** 实体 → DTO。children / buttons 由 Service 在 tree() 中填充，此处忽略。 */
    @Mapping(target = "children", ignore = true)
    @Mapping(target = "buttons", ignore = true)
    SysMenuDTO toDTO(SysMenu menu);

    /**
     * 创建请求 → 实体。parentId 由 Service 按模块/菜单分支设置；id / 审计字段由 Service / 框架处理。
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "parentId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    SysMenu toEntity(SysMenuCreateRequest request);

    /**
     * 更新请求合并到已有实体（不支持移动节点，parentId 不映射）。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "parentId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(SysMenuUpdateRequest request, @MappingTarget SysMenu menu);
}
