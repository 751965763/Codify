package io.github.kevin.shellforge.converter;

import io.github.kevin.shellforge.entity.Chapter;
import io.github.kevin.shellforge.web.dto.ChapterCreateRequest;
import io.github.kevin.shellforge.web.dto.ChapterDTO;
import io.github.kevin.shellforge.web.dto.ChapterUpdateRequest;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * 章节 DTO / 请求 与实体之间的 MapStruct 映射。
 *
 * <p>id / 审计字段 / createdBy 由框架或 Service 层处理，转换层忽略；
 * {@code nullValuePropertyMappingStrategy = IGNORE} 保证部分更新不覆盖原值。
 */
@Mapper(componentModel = "spring")
public interface ChapterConvertMapper {

    /** 实体 → DTO。 */
    ChapterDTO toDTO(Chapter chapter);

    /** 创建请求 → 实体。id / 审计字段 / createdBy 由框架处理，此处忽略。 */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Chapter toEntity(ChapterCreateRequest request);

    /**
     * 更新请求合并到已有实体。
     * {@code nullValuePropertyMappingStrategy = IGNORE}：请求中为 null 的字段不覆盖实体原值。
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void applyUpdate(ChapterUpdateRequest request, @MappingTarget Chapter chapter);
}
