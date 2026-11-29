package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/** 创建学习章节请求。 */
@Getter
@Setter
public class ChapterCreateRequest {

    @NotBlank(message = "章节名称不能为空")
    private String name;

    private String description;

    private Integer sort = 0;

    private Integer status = 1;
}
