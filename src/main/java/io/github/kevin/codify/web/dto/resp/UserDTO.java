package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 用户数据传输对象（对外暴露，绝不返回 {@code passwordEnc} 等敏感字段）。
 *
 * <p>{@code roleIds} 为当前用户已分配的角色 id 列表，便于前端分配弹窗回显。
 */
@Getter
@Setter
public class UserDTO {

    private Long id;
    private String username;
    private String nickname;
    private Integer status;
    private String email;
    private String phone;
    private LocalDateTime lastLoginTime;
    private Integer loginFailCount;
    private Long createdBy;
    private Long orgId;
    private String orgName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 当前用户已分配的角色 id 列表（回显用） */
    private List<Long> roleIds;
}
