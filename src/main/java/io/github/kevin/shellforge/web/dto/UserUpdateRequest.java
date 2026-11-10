package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 更新用户请求体（部分更新，所有字段均可为空；password 非空时重新 BCrypt 加密）。
 */
@Getter
@Setter
public class UserUpdateRequest {

    private String username;

    private String nickname;

    /** 若非空，则重新加密存储 */
    private String password;

    private Integer status;

    private String email;

    private String phone;

    /** 所属组织ID（可选，软关联 organization.id） */
    private Long orgId;
}
