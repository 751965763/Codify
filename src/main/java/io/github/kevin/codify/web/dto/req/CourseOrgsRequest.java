package io.github.kevin.codify.web.dto.req;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 课程关联组织请求（全量覆盖：提交的组织集合即最终关联）。 */
@Getter
@Setter
public class CourseOrgsRequest {

    @NotNull(message = "组织ID列表不能为空")
    @Schema(description = "组织ID集合，空集合表示解除全部组织关联")
    private List<Long> orgIds;

    @Schema(description = "把课程内尚未编班（class_id 为空）的学生编入该班级；为空表示不编班")
    private Long classId;
}
