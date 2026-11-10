package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.Organization;
import io.github.kevin.shellforge.web.dto.OrganizationCreateRequest;
import io.github.kevin.shellforge.web.dto.OrganizationDTO;
import io.github.kevin.shellforge.web.dto.OrganizationUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 组织 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>userCount 不在转换层填充（避免逐条查询），由 Service 层在 {@code page}/{@code list} 中批量回填。
 * 实体中存在但请求中不存在的字段（id、审计字段）需显式 ignore，避免 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface OrganizationConvertMapper {

    /** 实体 → DTO。userCount 由 Service 批量填充，此处忽略。 */
    @Mapping(target = "userCount", ignore = true)
    OrganizationDTO toDTO(Organization organization);

    /** 创建请求 → 实体。id / 审计字段由框架处理，此处忽略。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Organization toEntity(OrganizationCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(OrganizationUpdateRequest request, @MappingTarget Organization organization);
}
