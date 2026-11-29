package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 角色数据传输对象。{@code permissionIds} 为当前角色已分配的权限 id 列表，便于分配弹窗回显。
 */
@Getter
@Setter
public class RoleDTO {

    private Long id;
    private String name;
    private String code;
    private String description;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 当前角色已分配的权限 id 列表（回显用） */
    private List<Long> permissionIds;
}
