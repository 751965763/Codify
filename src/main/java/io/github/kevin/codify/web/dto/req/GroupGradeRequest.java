package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 小组统一评分请求（G3）。 */
@Getter
@Setter
public class GroupGradeRequest {

    /** 小组分 0-100；组内已提交成员同分。 */
    @NotNull(message = "小组分不能为空")
    @Min(value = 0, message = "小组分不能小于 0")
    @Max(value = 100, message = "小组分不能大于 100")
    private Integer score;

    /** 教师评语（可选），与个人评分共用 1024 长度。 */
    @Size(max = 1024, message = "评语不能超过 1024 字")
    private String comment;
}
