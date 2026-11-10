package io.github.kevin.shellforge.web.dto;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 知识点数据传输对象。
 */
@Getter
@Setter
public class KnowledgePointDTO {

    private Long id;
    private String name;
    private String description;
    private String category;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
