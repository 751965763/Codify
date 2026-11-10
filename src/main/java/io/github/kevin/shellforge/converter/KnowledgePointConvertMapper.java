package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.KnowledgePoint;
import io.github.kevin.shellforge.web.dto.KnowledgePointCreateRequest;
import io.github.kevin.shellforge.web.dto.KnowledgePointDTO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 知识点 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>创建与更新共用 {@link KnowledgePointCreateRequest}（U == C）；{@code nullValuePropertyMappingStrategy =
 * IGNORE} 保证更新时仅覆盖非 null 字段。实体中存在但请求中不存在的字段（id、审计字段）需显式 ignore，
 * 避免 unmapped target 错误。
 */
@Mapper(componentModel = "spring")
public interface KnowledgePointConvertMapper {

    /** 实体 → DTO（字段同名自动映射，无需忽略）。 */
    KnowledgePointDTO toDTO(KnowledgePoint knowledgePoint);

    /** 创建请求 → 实体。id / 审计字段由框架处理，此处忽略。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    KnowledgePoint toEntity(KnowledgePointCreateRequest request);

    /**
     * 更新请求合并到已有实体（与创建请求同源）。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(KnowledgePointCreateRequest request, @MappingTarget KnowledgePoint knowledgePoint);
}
