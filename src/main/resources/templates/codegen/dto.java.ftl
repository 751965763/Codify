package ${names.rootPackage}.web.dto.resp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ${names.pascalName}DTO {

    private ${pk.javaType} ${pk.javaName};
<#list meta.columns as col>
<#if col.primaryKey == false>    private ${col.javaType} ${col.javaName};
</#if></#list>}
