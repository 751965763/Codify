package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 组织数据传输对象（对外暴露）。
 *
 * <p>{@code userCount} 为当前组织下归属用户数（软关联 {@code user.org_id}），由 service 聚合回填。
 */
@Getter
@Setter
public class OrganizationDTO {

    private Long id;
    private String name;
    private String code;
    private String description;
    private Integer status;
    private Long userCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
