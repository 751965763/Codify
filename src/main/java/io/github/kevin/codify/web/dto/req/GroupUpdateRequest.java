package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 修改学生小组请求（字段为空表示不修改）。 */
@Getter
@Setter
public class GroupUpdateRequest {

    @Size(max = 64, message = "小组名称不超过 64 个字符")
    private String name;

    private Long classId;

    @Size(max = 255, message = "小组说明不超过 255 个字符")
    private String description;

    /** 1 启用 / 0 归档。 */
    @Min(value = 0, message = "状态只能为 0 或 1")
    @Max(value = 1, message = "状态只能为 0 或 1")
    private Integer status;
}
