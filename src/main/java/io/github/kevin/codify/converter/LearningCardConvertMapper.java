package io.github.kevin.codify.converter;

import io.github.kevin.codify.entity.LearningCard;
import io.github.kevin.codify.mapper.projection.LearningCardDetailProjection;
import io.github.kevin.codify.web.dto.req.LearningCardCreateRequest;
import io.github.kevin.codify.web.dto.resp.LearningCardDTO;
import io.github.kevin.codify.web.dto.req.LearningCardUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 学习卡片 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>关联知识点 {@code knowledgePointIds} / 章节名 / 学习状态 / 累计时长等 enrichment 字段不在转换层填充
 * （避免逐条查询造成 N+1 或误写关联表），由 Service 层在 {@code toDTO} 中补充；
 * 创建/更新时知识点关联由 Service 调用 {@code replaceKnowledgePoints} 单独维护。
 *
 * <p>{@code knowledgePointIds} 仅存在于请求/ DTO，是实体的「独有/关联」字段，通过
 * 共享配置的 {@code unmappedSourcePolicy = IGNORE} 整体忽略，避免告警。其余实体独有字段
 * （id、status、createdBy、审计字段）需显式 ignore，避免 unmapped target 错误。
 */
@Mapper(config = BaseMapperConfig.class)
public interface LearningCardConvertMapper {

    /**
     * 实体 → DTO：仅映射实体派生字段。
     * enrichment 字段（chapterName / learningStatus / accumulatedDurationSec /
     * knowledgePointIds / knowledgePointNames）由 Service 层补充，此处忽略。
     */
    @Mapping(target = "chapterName", ignore = true)
    @Mapping(target = "learningStatus", ignore = true)
    @Mapping(target = "accumulatedDurationSec", ignore = true)
    @Mapping(target = "knowledgePointIds", ignore = true)
    @Mapping(target = "knowledgePointNames", ignore = true)
    LearningCardDTO toDTO(LearningCard card);

    @Mapping(target = "knowledgePointIds", ignore = true)
    @Mapping(target = "knowledgePointNames", ignore = true)
    LearningCardDTO toDTO(LearningCardDetailProjection card);

    /**
     * 创建请求 → 实体：映射基础字段。
     * status 在 Service 强制为 1，createdBy 由 Service 注入，审计字段自动填充；
     * knowledgePointIds 关联由 Service 另行维护，此处忽略（unmappedSourcePolicy）。
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    LearningCard toEntity(LearningCardCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值；
     * knowledgePointIds 关联由 Service 在 applyUpdate 后另行替换；status 不在更新请求中，保持原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(LearningCardUpdateRequest request, @MappingTarget LearningCard card);
}
