package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.web.dto.UserCreateRequest;
import io.github.kevin.shellforge.web.dto.UserDTO;
import io.github.kevin.shellforge.web.dto.UserUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 用户 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>passwordEnc 不在转换层填充：创建时由 Service 调用 BCrypt 加密后写入；更新时仅当
 * 请求 password 非空才加密。roleIds / orgName 由 Service 层批量回填，此处忽略。
 * 实体中存在但请求/ DTO 中不存在的字段（id、passwordEnc、lastLoginTime、loginFailCount、
 * createdBy、审计字段）需显式 ignore，避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface UserConvertMapper {

    /** 实体 → DTO。roleIds / orgName 由 Service 批量填充，此处忽略。 */
    @Mapping(target = "roleIds", ignore = true)
    @Mapping(target = "orgName", ignore = true)
    UserDTO toDTO(User user);

    /**
     * 创建请求 → 实体。passwordEnc 由 Service 加密写入；其余实体独有字段（id、审计字段等）由框架处理。
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "passwordEnc", ignore = true)
    @Mapping(target = "lastLoginTime", ignore = true)
    @Mapping(target = "loginFailCount", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    User toEntity(UserCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值；
     * passwordEnc 由 Service 在 password 非空时加密写入，此处忽略。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "passwordEnc", ignore = true)
    @Mapping(target = "lastLoginTime", ignore = true)
    @Mapping(target = "loginFailCount", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(UserUpdateRequest request, @MappingTarget User user);
}
