package [( ${names.packageName} )];
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class [( ${names.pascalName} )]DTO {

    private [( ${pk.javaType} )] [( ${pk.javaName} )];
<th:block th:each="col : ${meta.columns}">
<th:block th:if="${not col.primaryKey}">    private <th:block th:utext="${col.javaType}"/> <th:block th:utext="${col.javaName}"/>;
</th:block></th:block>
}
