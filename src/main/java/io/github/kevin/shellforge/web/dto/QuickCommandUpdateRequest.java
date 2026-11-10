package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/** 更新快速命令请求（字段均可空）。 */
@Getter
@Setter
public class QuickCommandUpdateRequest {

    private Long groupId;
    private String name;
    private String content;
    private Integer sort;
    private Integer status;
}
