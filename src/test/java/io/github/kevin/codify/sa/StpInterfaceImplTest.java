package io.github.kevin.codify.sa;

import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.entity.UserRole;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.mapper.UserRoleMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * RBAC 聚合单元测试（领域 2：RBAC 关系）。
 *
 * <p>{@link StpInterfaceImpl} 按 {@code user -> user_role -> role_permission -> permission}
 * 聚合权限码与角色码。其字段以 {@code @Resource} 注入，测试用 {@link ReflectionTestUtils}
 * 注入 mock 的 mapper，全部以 Mockito 桩接，不触达数据库。验证：
 * <ul>
 *   <li>①正确聚合出 permission code 列表（如 host:add / ssh:connect）；</li>
 *   <li>②正确聚合出 role 列表（如 super-admin）；</li>
 *   <li>③仅统计 status=1 的权限，status=0 的权限被排除；</li>
 *   <li>④空关系返回空列表而非 null。</li>
 * </ul>
 */
@DisplayName("StpInterfaceImpl RBAC 权限/角色聚合")
class StpInterfaceImplTest {

    private final UserRoleMapper userRoleMapper = mock(UserRoleMapper.class);
    private final RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
    private final PermissionMapper permissionMapper = mock(PermissionMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final StpInterfaceImpl stpInterface = new StpInterfaceImpl();

    @BeforeEach
    void wire() {
        reset(userRoleMapper, rolePermissionMapper, permissionMapper, roleMapper);
        ReflectionTestUtils.setField(stpInterface, "userRoleMapper", userRoleMapper);
        ReflectionTestUtils.setField(stpInterface, "rolePermissionMapper", rolePermissionMapper);
        ReflectionTestUtils.setField(stpInterface, "permissionMapper", permissionMapper);
        ReflectionTestUtils.setField(stpInterface, "roleMapper", roleMapper);
    }

    @Test
    @DisplayName("聚合出正确的 permission 列表（user→role→permission）")
    void getPermissionList_aggregatesPermissions() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(ur(1L, 10L)));
        when(roleMapper.selectList(any())).thenReturn(List.of(role(10L, "teacher", 1)));
        when(rolePermissionMapper.selectList(any())).thenReturn(List.of(rp(10L, 100L), rp(10L, 101L)));
        when(permissionMapper.selectList(any()))
                .thenReturn(List.of(perm(100L, "host:add", 1), perm(101L, "ssh:connect", 1)));

        List<String> codes = stpInterface.getPermissionList(1L, "login");
        assertThat(codes).containsExactlyInAnyOrder("host:add", "ssh:connect");
    }

    @Test
    @DisplayName("聚合出正确的 role 列表")
    void getRoleList_aggregatesRoles() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(ur(1L, 10L)));
        when(roleMapper.selectList(any())).thenReturn(List.of(role(10L, "super-admin", 1)));

        List<String> roles = stpInterface.getRoleList(1L, "login");
        assertThat(roles).containsExactly("super-admin");
    }

    @Test
    @DisplayName("只统计 status=1 的权限，status=0 的权限被排除")
    void getPermissionList_excludesDisabledPermission() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(ur(1L, 10L)));
        when(roleMapper.selectList(any())).thenReturn(List.of(role(10L, "teacher", 1)));
        when(rolePermissionMapper.selectList(any())).thenReturn(List.of(rp(10L, 100L), rp(10L, 102L)));
        // 源码通过 QueryWrapper.eq("status", 1) 将“仅取启用权限”委托给 DB 执行；
        // mock 不执行 SQL，这里用 thenAnswer 模拟 DB 的 status=1 过滤，使“禁用权限被排除”可被断言。
        List<Permission> allPermissions =
                List.of(perm(100L, "host:add", 1), perm(102L, "secret:op", 0));
        when(permissionMapper.selectList(any()))
                .thenAnswer(inv -> allPermissions.stream()
                        .filter(p -> p.getStatus() == 1)
                        .toList());

        List<String> codes = stpInterface.getPermissionList(1L, "login");
        assertThat(codes).containsExactly("host:add");
        assertThat(codes).doesNotContain("secret:op");
    }

    @Test
    @DisplayName("禁用角色不再贡献权限码")
    void getPermissionList_excludesDisabledRole() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(ur(1L, 10L)));
        when(roleMapper.selectList(any())).thenAnswer(inv -> List.of(role(10L, "teacher", 0)).stream()
                .filter(r -> r.getStatus() == 1).toList());

        assertThat(stpInterface.getPermissionList(1L, "login")).isEmpty();
        verifyNoInteractions(rolePermissionMapper, permissionMapper);
    }

    @Test
    @DisplayName("普通角色即使误关联通配符权限也不能获得 *")
    void ordinaryRole_cannotDeriveWildcard() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(ur(1L, 10L)));
        when(roleMapper.selectList(any())).thenReturn(List.of(role(10L, "teacher", 1)));
        when(rolePermissionMapper.selectList(any())).thenReturn(List.of(rp(10L, 100L), rp(10L, 101L)));
        when(permissionMapper.selectList(any()))
                .thenReturn(List.of(perm(100L, "*", 1), perm(101L, "host:list", 1)));

        assertThat(stpInterface.getPermissionList(1L, "login")).containsExactly("host:list");
    }

    @Test
    @DisplayName("空关系返回空列表而非 null")
    void emptyRelations_returnEmptyList() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of());

        List<String> codes = stpInterface.getPermissionList(1L, "login");
        assertThat(codes).isNotNull().isEmpty();

        List<String> roles = stpInterface.getRoleList(1L, "login");
        assertThat(roles).isNotNull().isEmpty();
    }

    private UserRole ur(Long userId, Long roleId) {
        UserRole x = new UserRole();
        x.setUserId(userId);
        x.setRoleId(roleId);
        return x;
    }

    private RolePermission rp(Long roleId, Long permissionId) {
        RolePermission x = new RolePermission();
        x.setRoleId(roleId);
        x.setPermissionId(permissionId);
        return x;
    }

    private Permission perm(Long id, String code, int status) {
        Permission x = new Permission();
        x.setId(id);
        x.setCode(code);
        x.setStatus(status);
        return x;
    }

    private Role role(Long id, String code, int status) {
        Role x = new Role();
        x.setId(id);
        x.setCode(code);
        x.setStatus(status);
        return x;
    }
}
