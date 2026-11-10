package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/** 学习章节对外 DTO。 */
@Getter
@Setter
public class ChapterDTO {

    private Long id;
    private String name;
    private String description;
    private Integer sort;
    private Integer status;
    private Long createdBy;
}
