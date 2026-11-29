package io.github.kevin.codify.sa;

import cn.dev33.satoken.stp.StpInterface;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.entity.UserRole;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.mapper.UserRoleMapper;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Sa-Token 权限接口实现。
 *
 * <p>依据 {@code user -> user_role -> role_permission -> permission} 的关联，
 * 聚合出当前登录用户的角色码集合与权限码（permission.code）集合（仅取启用状态）。
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    @Resource
    private UserRoleMapper userRoleMapper;

    @Resource
    private RolePermissionMapper rolePermissionMapper;

    @Resource
    private PermissionMapper permissionMapper;

    @Resource
    private RoleMapper roleMapper;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = parseId(loginId);
        List<Long> roleIds = roleIdsOfUser(userId);
        if (roleIds.isEmpty()) {
            return List.of();
        }

        List<Role> activeRoles = roleMapper
                .selectList(new QueryWrapper<Role>().in("id", roleIds).eq("status", 1));
        if (activeRoles.isEmpty()) {
            return List.of();
        }
        List<Long> activeRoleIds = activeRoles.stream().map(Role::getId).toList();
        List<String> roleCodes = activeRoles.stream()
                .map(Role::getCode)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (roleCodes.contains("super-admin")) {
            // super-admin 拥有全部权限：返回通配符 "*" + permission 表中所有启用的权限码。
            // 通配符 "*" 由自定义 StpLogic（WildcardStpLogic）在 hasPermission 中识别，
            // 确保 @SaCheckPermission 对 super-admin 全部放行，即使权限码未在 permission 表中登记。
            List<String> allCodes = permissionMapper
                    .selectList(new QueryWrapper<Permission>().eq("status", 1))
                    .stream()
                    .map(Permission::getCode)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            allCodes.add(0, "*");
            return allCodes;
        }

        List<Long> permissionIds = rolePermissionMapper
                .selectList(new QueryWrapper<RolePermission>().in("role_id", activeRoleIds))
                .stream()
                .map(RolePermission::getPermissionId)
                .toList();
        if (permissionIds.isEmpty()) {
            return List.of();
        }
        return permissionMapper
                .selectList(new QueryWrapper<Permission>().in("id", permissionIds).eq("status", 1))
                .stream()
                .map(Permission::getCode)
                .filter(code -> Objects.nonNull(code) && !code.equals("*"))
                .collect(Collectors.toList());
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        List<Long> roleIds = roleIdsOfUser(parseId(loginId));
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper
                .selectList(new QueryWrapper<Role>().in("id", roleIds).eq("status", 1))
                .stream()
                .map(Role::getCode)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    private List<Long> roleIdsOfUser(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return userRoleMapper
                .selectList(new QueryWrapper<UserRole>().eq("user_id", userId))
                .stream()
                .map(UserRole::getRoleId)
                .toList();
    }

    private Long parseId(Object loginId) {
        if (loginId == null) {
            return null;
        }
        if (loginId instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(loginId.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
