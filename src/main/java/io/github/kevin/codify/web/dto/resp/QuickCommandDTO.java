package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 快速命令对外 DTO。 */
@Getter
@Setter
public class QuickCommandDTO {

    private Long id;
    private Long groupId;
    private String name;
    private String content;
    private Integer sort;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
