package [( ${names.packageName} )];
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
<th:block th:if="${meta.hasAudit}">import com.baomidou.mybatisplus.annotation.FieldFill;
import io.github.kevin.shellforge.common.HasAudit;
</th:block>import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("`[( ${meta.tableName} )]`")
public class [( ${names.pascalName} )]<th:block th:if="${meta.hasAudit}"> implements HasAudit</th:block> {

    @TableId(value = "`[( ${pk.columnName} )]`", type = IdType.AUTO)
    private [( ${pk.javaType} )] [( ${pk.javaName} )];

<th:block th:each="col : ${cols}">
    @TableField("`<th:block th:utext="${col.columnName}"/>`")
    private <th:block th:utext="${col.javaType}"/> <th:block th:utext="${col.javaName}"/>;
</th:block>
<th:block th:if="${meta.hasAudit}">
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
</th:block>
}
