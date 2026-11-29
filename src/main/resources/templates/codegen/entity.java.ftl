package ${names.rootPackage}.entity;

<#if meta.hasAudit>import com.baomidou.mybatisplus.annotation.FieldFill;
</#if>import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
<#if meta.hasAudit>import io.github.kevin.codify.common.HasAudit;
</#if>import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("`${meta.tableName}`")
public class ${names.pascalName}<#if meta.hasAudit> implements HasAudit</#if> {

    @TableId(value = "`${pk.columnName}`", type = <#if pk.autoIncrement>IdType.AUTO<#else>IdType.INPUT</#if>)
    private ${pk.javaType} ${pk.javaName};
<#list cols as col>

    @TableField("`${col.columnName}`")
    private ${col.javaType} ${col.javaName};
</#list><#if meta.hasAudit>

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
</#if>}
