package ${names.rootPackage}.converter;

import io.github.kevin.codify.converter.BaseMapperConfig;
import io.github.kevin.codify.entity.${names.pascalName};
import io.github.kevin.codify.web.dto.req.${names.pascalName}CreateRequest;
import io.github.kevin.codify.web.dto.req.${names.pascalName}UpdateRequest;
import io.github.kevin.codify.web.dto.resp.${names.pascalName}DTO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(config = BaseMapperConfig.class)
public interface ${names.pascalName}ConvertMapper {

    ${names.pascalName}DTO toDTO(${names.pascalName} entity);

    @Mapping(target = "${pk.javaName}", ignore = true)
<#if meta.hasAudit>    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
</#if>    ${names.pascalName} toEntity(${names.pascalName}CreateRequest request);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "${pk.javaName}", ignore = true)
<#if meta.hasAudit>    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
</#if>    void applyUpdate(${names.pascalName}UpdateRequest request, @MappingTarget ${names.pascalName} entity);
}
