package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.web.dto.HostCreateRequest;
import io.github.kevin.shellforge.web.dto.HostDTO;
import io.github.kevin.shellforge.web.dto.HostUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 主机 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>密文字段（passwordEnc / privateKeyEnc / passphraseEnc）由 Service 加密后写入；
 * userId 由 Service 注入当前用户；审计字段由框架处理；明文 transient 字段
 * （password / privateKey / passphrase）仅用于 SSH 连接，不写入实体。
 * 实体中存在但请求中不存在的字段需显式 ignore，避免 MapStruct 报 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface HostConvertMapper {

    /** 实体 → DTO（不含任何凭据字段）。 */
    HostDTO toDTO(Host host);

    /**
     * 创建请求 → 实体。密文与明文凭证字段、userId、审计字段由 Service / 框架处理。
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "passwordEnc", ignore = true)
    @Mapping(target = "privateKeyEnc", ignore = true)
    @Mapping(target = "passphraseEnc", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "privateKey", ignore = true)
    @Mapping(target = "passphrase", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Host toEntity(HostCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值；
     * 密文 / 明文凭证字段由 Service 在非空时加密写入，此处忽略。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "passwordEnc", ignore = true)
    @Mapping(target = "privateKeyEnc", ignore = true)
    @Mapping(target = "passphraseEnc", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "privateKey", ignore = true)
    @Mapping(target = "passphrase", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(HostUpdateRequest request, @MappingTarget Host host);
}
