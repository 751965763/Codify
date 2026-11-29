<#assign hasRequired = false><#list cols as col><#if col.nullable == false><#assign hasRequired = true></#if></#list>package ${names.rootPackage}.web.dto.req;

<#if hasRequired>import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
</#if>import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ${names.pascalName}CreateRequest {
<#list cols as col>
<#if col.nullable == false && col.javaType == "String">    @NotBlank
<#elseif col.nullable == false>    @NotNull
</#if>    private ${col.javaType} ${col.javaName};
</#list>}
