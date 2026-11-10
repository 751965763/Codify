package [( ${names.packageName} )];
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring")
public interface [( ${names.pascalName} )]ConvertMapper {

    [( ${names.pascalName} )]DTO toDTO([( ${names.pascalName} )] entity);

    @Mapping(target = "[( ${pk.javaName} )]", ignore = true)
<th:block th:if="${meta.hasAudit}">    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
</th:block>    [( ${names.pascalName} )] toEntity([( ${names.pascalName} )]CreateRequest request);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "[( ${pk.javaName} )]", ignore = true)
<th:block th:if="${meta.hasAudit}">    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
</th:block>    void applyUpdate([( ${names.pascalName} )]UpdateRequest request, @MappingTarget [( ${names.pascalName} )] entity);
}
