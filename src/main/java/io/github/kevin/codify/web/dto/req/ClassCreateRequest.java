package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 创建班级请求。 */
@Getter
@Setter
public class ClassCreateRequest {

    @NotBlank(message = "班级名称不能为空")
    @Size(max = 64)
    private String name;

    @Size(max = 32)
    private String term;
}
