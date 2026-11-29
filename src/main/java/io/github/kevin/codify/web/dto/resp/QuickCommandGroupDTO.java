package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 快速命令分组对外 DTO。 */
@Getter
@Setter
public class QuickCommandGroupDTO {

    private Long id;
    private Long userId;
    private String name;
    private String description;
    private Integer sort;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
