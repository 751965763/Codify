package io.github.kevin.codify.security;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class RbacMutationPolicy {

    private static final String SUPER_ADMIN = "super-admin";
    private static final String WILDCARD = "*";

    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;

    public RbacMutationPolicy(PermissionMapper permissionMapper, RolePermissionMapper rolePermissionMapper) {
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
    }

    public void assertCanCreateRole(String code) {
        assertReservedRoleAllowed(code);
    }

    public void assertCanMutateRole(Role role) {
        assertReservedRoleAllowed(role.getCode());
    }

    public void assertPermissionCodeAllowed(String code) {
        if (WILDCARD.equals(code)) {
            throw new BusinessException(ApiCode.FORBIDDEN, "通配符权限只能由超级管理员角色派生");
        }
    }

    public void assertPermissionIdsAssignable(Collection<Long> permissionIds) {
        if (permissionIds == null || permissionIds.isEmpty() || isSuperAdmin()) {
            return;
        }
        List<Permission> permissions = permissionMapper.selectBatchIds(permissionIds);
        assertGrantSubset(permissions.stream().map(Permission::getCode).toList());
    }

    public void assertRolesAssignable(List<Role> roles) {
        if (roles == null || roles.isEmpty() || isSuperAdmin()) {
            return;
        }
        roles.forEach(role -> assertReservedRoleAllowed(role.getCode()));
        List<Long> roleIds = roles.stream().map(Role::getId).filter(Objects::nonNull).toList();
        if (roleIds.isEmpty()) {
            return;
        }
        List<Long> permissionIds = rolePermissionMapper.selectList(
                        new LambdaQueryWrapper<RolePermission>().in(RolePermission::getRoleId, roleIds))
                .stream().map(RolePermission::getPermissionId).filter(Objects::nonNull).distinct().toList();
        if (!permissionIds.isEmpty()) {
            assertGrantSubset(permissionMapper.selectBatchIds(permissionIds).stream()
                    .map(Permission::getCode).toList());
        }
    }

    private void assertReservedRoleAllowed(String code) {
        if (SUPER_ADMIN.equals(code) && !isSuperAdmin()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "仅超级管理员可以管理超级管理员角色");
        }
    }

    private void assertGrantSubset(List<String> grantedCodes) {
        Set<String> currentCodes;
        try {
            currentCodes = StpUtil.getPermissionList().stream().filter(Objects::nonNull)
                    .collect(Collectors.toSet());
        } catch (Exception e) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无法验证当前权限，拒绝授权");
        }
        if (currentCodes.contains("*")) {
            throw new BusinessException(ApiCode.FORBIDDEN, "普通角色不得使用通配符授权");
        }
        if (grantedCodes.stream().anyMatch(code -> code == null || !currentCodes.contains(code))) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权授予超出自身范围的权限");
        }
    }

    public boolean isSuperAdmin() {
        try {
            return StpUtil.isLogin() && StpUtil.hasRole(SUPER_ADMIN);
        } catch (Exception e) {
            return false;
        }
    }
}
