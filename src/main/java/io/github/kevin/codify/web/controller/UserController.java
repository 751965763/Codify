package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.req.AssignRoleRequest;
import io.github.kevin.codify.web.dto.req.ChangePasswordRequest;
import io.github.kevin.codify.web.dto.req.UserCreateRequest;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.dto.resp.UserInfo;
import io.github.kevin.codify.web.dto.resp.UserImportResult;
import io.github.kevin.codify.web.dto.req.UserImportRow;
import io.github.kevin.codify.web.dto.req.UserUpdateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户控制器。
 *
 * <p>提供当前用户信息（{@code /api/user/info}）与用户管理 CRUD / 角色分配。
 * 写操作受 Sa-Token 权限注解保护。
 */
@Validated
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * 当前用户信息：由 Sa-Token 登录态解析 userId，聚合角色码。密码永不返回。
     */
    @SaCheckPermission("self:profile:view")
    @GetMapping("/user/info")
    public R<UserInfo> info() {
        Long userId = StpUtil.getLoginIdAsLong();
        UserDTO user = userService.getUserDTOById(userId);
        return R.ok(UserInfo.from(user, StpUtil.getRoleList(), StpUtil.getTokenValue()));
    }

    /**
     * 修改当前登录用户密码（个人中心）。
     *
     * <p>需独立个人密码权限（{@code self:password:update}），不授予用户管理权限；校验旧密码后以 BCrypt 加密写入。
     * 请求体不记入操作日志，密码明文不落任何日志。
     */
    @SaCheckPermission("self:password:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改个人密码", menuName = "个人中心")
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
    public R<PageResult<UserDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long orgId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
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

    /**
     * 批量导入用户：每行只需用户名、昵称、所属组织名称（组织需已存在）。
     * 单位置错误（重名、组织不存在等）只跳过该行，不影响其他行。
     */
    @SaCheckPermission("user:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "批量导入用户", menuName = "用户管理")
    @PostMapping("/users/import")
    public R<UserImportResult> importUsers(@Valid @RequestBody List<@Valid UserImportRow> rows) {
        return R.ok(userService.importUsers(rows));
    }

    @SaCheckPermission("user:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改用户", menuName = "用户管理",
            beforeState = "@userServiceImpl.getUserDTOById(#p0).status", afterState = "#result.data.status")
    @PutMapping("/users/{id}")
    public R<UserDTO> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return R.ok(userService.update(id, request));
    }

    /** 重置密码请求（newPassword 可空=自动生成临时密码）。 */
    @Getter
    @Setter
    public static class ResetPasswordRequest {
        private String newPassword;
    }

    /** 重置密码结果。 */
    public record ResetPasswordResult(String tempPassword) {
    }

    @SaCheckPermission("user:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除用户", menuName = "用户管理")
    @DeleteMapping("/users/{id}")
    public R<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return R.ok();
    }

    /**
     * 管理员重置用户密码：不传 newPassword 则生成 8 位临时密码（返回给管理员转告学生）。
     * 重置后该用户全部刷新令牌撤销，需用新密码重新登录。
     */
    @SaCheckPermission("user:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "重置用户密码", menuName = "用户管理")
    @PutMapping("/users/{id}/reset-password")
    public R<ResetPasswordResult> resetPassword(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ResetPasswordRequest request) {
        String temp = userService.resetPasswordByAdmin(id,
                request == null ? null : request.getNewPassword());
        return R.ok(new ResetPasswordResult(temp));
    }

    @SaCheckPermission("user:assign")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "分配用户角色", menuName = "用户管理")
    @PostMapping("/users/{id}/roles")
    public R<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRoleRequest request) {
        userService.assignRoles(id, request.getRoleIds());
        return R.ok();
    }
}
