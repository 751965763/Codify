package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/** 更新学习章节请求（字段均可空）。 */
@Getter
@Setter
public class ChapterUpdateRequest {

    private String name;
    private String description;
    private Integer sort;
    private Integer status;
}
