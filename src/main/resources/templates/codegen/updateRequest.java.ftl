package [( ${names.packageName} )];
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class [( ${names.pascalName} )]UpdateRequest {
<th:block th:each="col : ${cols}">    private <th:block th:utext="${col.javaType}"/> <th:block th:utext="${col.javaName}"/>;
</th:block>
}
