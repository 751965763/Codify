package io.github.kevin.codify.converter;

import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import io.github.kevin.codify.web.dto.resp.RoleDTO;
import io.github.kevin.codify.web.dto.req.RoleUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 角色 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>permissionIds 不在转换层填充（避免逐条查询造成 N+1），由 Service 层在
 * {@code page}/{@code list} 中批量回填。
 */
@Mapper(config = BaseMapperConfig.class)
public interface RoleConvertMapper {

    /** 实体 → DTO。permissionIds 由 Service 批量填充，此处忽略。 */
    @Mapping(target = "permissionIds", ignore = true)
    RoleDTO toDTO(Role role);

    /** 创建请求 → 实体。id / 审计字段由框架处理，此处忽略。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Role toEntity(RoleCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(RoleUpdateRequest request, @MappingTarget Role role);
}
