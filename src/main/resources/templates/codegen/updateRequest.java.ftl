package ${names.rootPackage}.web.dto.req;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ${names.pascalName}UpdateRequest {
<#list cols as col>    private ${col.javaType} ${col.javaName};
</#list>}
