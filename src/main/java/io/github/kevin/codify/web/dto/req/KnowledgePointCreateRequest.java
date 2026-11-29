package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建知识点请求体。
 */
@Getter
@Setter
public class KnowledgePointCreateRequest {

    @NotBlank(message = "知识点名称不能为空")
    private String name;

    private String description;

    private String category;
}
