package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 主机分组对外 DTO（children 用于树形展示）。 */
@Getter
@Setter
public class HostGroupDTO {

    private Long id;
    private Long userId;
    private String name;
    private String description;
    private Long parentId;
    private Integer sort;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<HostGroupDTO> children;
}
