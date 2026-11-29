package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.PermissionConvertMapper;
import io.github.kevin.codify.converter.RoleConvertMapper;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.mapper.SysMenuMapper;
import io.github.kevin.codify.security.RbacMutationPolicy;
import io.github.kevin.codify.service.SysMenuService;
import io.github.kevin.codify.web.dto.req.PermissionCreateRequest;
import io.github.kevin.codify.web.dto.req.PermissionUpdateRequest;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("RBAC Service 写操作防提权接入")
class RbacServiceMutationTest {

    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
    private final RoleConvertMapper roleConverter = mock(RoleConvertMapper.class);
    private final PermissionMapper permissionMapper = mock(PermissionMapper.class);
    private final SysMenuMapper menuMapper = mock(SysMenuMapper.class);
    private final PermissionConvertMapper permissionConverter = mock(PermissionConvertMapper.class);
    private final SysMenuService menuService = mock(SysMenuService.class);
    private final RbacMutationPolicy policy = mock(RbacMutationPolicy.class);
    private final RoleServiceImpl roleService =
            new RoleServiceImpl(roleMapper, rolePermissionMapper, roleConverter, policy);
    private final PermissionServiceImpl permissionService = new PermissionServiceImpl(
            permissionMapper, rolePermissionMapper, menuMapper, permissionConverter, menuService, policy);
    private final Role role = new Role();

    @BeforeEach
    void setUp() {
        role.setId(1L);
        role.setCode("teacher");
        when(roleMapper.selectById(1L)).thenReturn(role);
    }

    @Test
    @DisplayName("创建保留角色被拒绝 → 不写角色表")
    void createReservedRole_rejectedBeforeInsert() {
        RoleCreateRequest request = new RoleCreateRequest();
        request.setCode("super-admin");
        doThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertCanCreateRole("super-admin");

        assertThatThrownBy(() -> roleService.create(request)).isInstanceOf(BusinessException.class);
        verify(roleMapper, never()).insert(any(Role.class));
    }

    @Test
    @DisplayName("分配保留角色权限被拒绝 → 不删除旧授权、不写入新授权")
    void assignReservedRole_rejectedBeforeMutation() {
        doThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertCanMutateRole(role);

        assertThatThrownBy(() -> roleService.assignPermissions(1L, List.of(10L)))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(rolePermissionMapper);
    }

    @Test
    @DisplayName("删除保留角色被拒绝 → 不删角色与关联")
    void deleteReservedRole_rejectedBeforeMutation() {
        doThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertCanMutateRole(role);

        assertThatThrownBy(() -> roleService.delete(1L)).isInstanceOf(BusinessException.class);
        verify(roleMapper, never()).deleteById(any(Long.class));
        verifyNoInteractions(rolePermissionMapper);
    }

    @Test
    @DisplayName("创建通配符权限被拒绝 → 不查菜单、不写权限")
    void createWildcardPermission_rejectedBeforeMenuLookup() {
        PermissionCreateRequest request = new PermissionCreateRequest();
        request.setCode("*");
        request.setMenuId(2L);
        doThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertPermissionCodeAllowed("*");

        assertThatThrownBy(() -> permissionService.create(request)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(menuMapper);
        verify(permissionMapper, never()).insert(any(Permission.class));
    }

    @Test
    @DisplayName("改名为通配符权限被拒绝 → 不写权限")
    void updateToWildcard_rejectedBeforeUpdate() {
        Permission permission = new Permission();
        permission.setId(10L);
        permission.setCode("host:list");
        when(permissionMapper.selectById(10L)).thenReturn(permission);
        PermissionUpdateRequest request = new PermissionUpdateRequest();
        request.setCode("*");
        doThrow(new BusinessException(io.github.kevin.codify.common.ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertPermissionCodeAllowed("*");

        assertThatThrownBy(() -> permissionService.update(10L, request))
                .isInstanceOf(BusinessException.class);
        verify(permissionMapper, never()).updateById(any(Permission.class));
    }
}
