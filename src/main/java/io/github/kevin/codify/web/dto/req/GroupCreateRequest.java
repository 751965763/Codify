package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 新增学生小组请求。 */
@Getter
@Setter
public class GroupCreateRequest {

    @NotBlank(message = "小组名称不能为空")
    @Size(max = 64, message = "小组名称不超过 64 个字符")
    private String name;

    /** 所属班级（空 = 课程内跨班分组）。 */
    private Long classId;

    @Size(max = 255, message = "小组说明不超过 255 个字符")
    private String description;
}
