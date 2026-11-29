package io.github.kevin.codify.web.dto.req;

import lombok.Getter;
import lombok.Setter;

/** 更新快速命令分组请求（字段均可空）。 */
@Getter
@Setter
public class QuickCommandGroupUpdateRequest {

    private String name;
    private String description;
    private Integer sort;
    private Integer status;
}
