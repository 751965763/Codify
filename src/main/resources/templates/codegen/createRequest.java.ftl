package [( ${names.packageName} )];
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
<th:block th:if="${not #lists.isEmpty(cols.?[nullable == false])}">import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
</th:block>import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class [( ${names.pascalName} )]CreateRequest {
<th:block th:each="col : ${cols}">
<th:block th:if="${not col.nullable and col.javaType == 'String'}">    @NotBlank
</th:block><th:block th:if="${not col.nullable and col.javaType != 'String'}">    @NotNull
</th:block>    private <th:block th:utext="${col.javaType}"/> <th:block th:utext="${col.javaName}"/>;
</th:block>
}
