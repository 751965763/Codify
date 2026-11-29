package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.UserDTO;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 用户信息视图对象，字段对齐 vue-vben-admin 的 {@code BasicUserInfo} 契约。
 *
 * <ul>
 *   <li>{@code userId} 为字符串（前端类型定义为 string）；</li>
 *   <li>{@code realName} 为展示昵称（前端读取 realName）；</li>
 *   <li>{@code roles} 为角色编码数组，供前端访问权限判定；</li>
 *   <li>{@code token} 为当前访问令牌。</li>
 * </ul>
 *
 * <p>密码等敏感字段永不出现在此对象中。
 */
@Getter
@Setter
public class UserInfo {

    /** 用户 id（vben 类型为 string） */
    private String userId;

    /** 用户名 */
    private String username;

    /** 展示昵称（vben 读取 realName） */
    private String realName;

    /** 昵称（兼容常用命名） */
    private String nickname;

    /** 头像 */
    private String avatar;

    /** 角色编码数组，用于前端访问权限判定 */
    private List<String> roles;

    /** 当前 accessToken */
    private String token;

    /** Build the current-user view without exposing persistence entities. */
    public static UserInfo from(UserDTO user, List<String> roles, String token) {
        UserInfo info = new UserInfo();
        info.setUserId(user.getId() == null ? null : String.valueOf(user.getId()));
        info.setUsername(user.getUsername());
        String nickname = user.getNickname();
        if (nickname == null || nickname.isBlank()) {
            nickname = user.getUsername();
        }
        info.setRealName(nickname);
        info.setNickname(nickname);
        info.setAvatar("");
        info.setRoles(roles);
        info.setToken(token);
        return info;
    }
}
