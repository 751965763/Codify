package io.github.kevin.codify.web.dto.req;

import lombok.Getter;
import lombok.Setter;

/** 更新主机分组请求（字段均可空）。 */
@Getter
@Setter
public class HostGroupUpdateRequest {

    private String name;
    private String description;
    private Long parentId;
    private Integer sort;
    private Integer status;
}
