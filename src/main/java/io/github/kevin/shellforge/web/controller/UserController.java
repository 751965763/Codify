package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.service.UserService;
import io.github.kevin.shellforge.web.dto.AssignRoleRequest;
import io.github.kevin.shellforge.web.dto.ChangePasswordRequest;
import io.github.kevin.shellforge.web.dto.UserCreateRequest;
import io.github.kevin.shellforge.web.dto.UserDTO;
import io.github.kevin.shellforge.web.dto.UserInfo;
import io.github.kevin.shellforge.web.dto.UserUpdateRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户控制器。
 *
 * <p>提供当前用户信息（{@code /api/user/info}）与用户管理 CRUD / 角色分配。
 * 写操作受 Sa-Token 权限注解保护。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * 当前用户信息：由 Sa-Token 登录态解析 userId，聚合角色码。密码永不返回。
     */
    @GetMapping("/user/info")
    public R<UserInfo> info() {
        Long userId = StpUtil.getLoginIdAsLong();
        User user = userService.getById(userId);
        UserInfo vo = new UserInfo();
        vo.setUserId(String.valueOf(user.getId()));
        vo.setUsername(user.getUsername());
        String nickname = user.getNickname();
        if (nickname == null || nickname.isBlank()) {
            nickname = user.getUsername();
        }
        vo.setRealName(nickname);
        vo.setNickname(nickname);
        vo.setAvatar("");
        vo.setRoles(StpUtil.getRoleList());
        vo.setToken(StpUtil.getTokenValue());
        return R.ok(vo);
    }

    /**
     * 修改当前登录用户密码（个人中心）。
     *
     * <p>仅需登录态（无需 {@code user:update} 等权限码），校验旧密码后以 BCrypt 加密写入。
     * 请求体不记入操作日志，密码明文不落任何日志。
     */
    @PutMapping("/user/password")
    public R<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(
                StpUtil.getLoginIdAsLong(),
                request.getOldPassword(),
                request.getNewPassword());
        return R.ok();
    }

    @SaCheckPermission("user:list")
    @GetMapping("/users")
    public R<IPage<UserDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long orgId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(userService.getUserPage(keyword, orgId, current, size));
    }

    @SaCheckPermission("user:list")
    @GetMapping("/users/all")
    public R<List<UserDTO>> all() {
        return R.ok(userService.list());
    }

    @SaCheckPermission("user:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增用户", menuName = "用户管理")
    @PostMapping("/users")
    public R<UserDTO> create(@Valid @RequestBody UserCreateRequest request) {
        return R.ok(userService.create(request));
    }

    @SaCheckPermission("user:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改用户", menuName = "用户管理")
    @PutMapping("/users/{id}")
    public R<UserDTO> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return R.ok(userService.update(id, request));
    }

    @SaCheckPermission("user:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除用户", menuName = "用户管理")
    @DeleteMapping("/users/{id}")
    public R<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return R.ok();
    }

    @SaCheckPermission("user:assign")
    @PostMapping("/users/{id}/roles")
    public R<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRoleRequest request) {
        userService.assignRoles(id, request.getRoleIds());
        return R.ok();
    }
}
