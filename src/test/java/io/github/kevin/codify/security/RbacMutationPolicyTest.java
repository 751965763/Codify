package io.github.kevin.codify.security;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("RBAC 写授权防提权策略")
class RbacMutationPolicyTest {

    private final PermissionMapper permissionMapper = mock(PermissionMapper.class);
    private final RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
    private final RbacMutationPolicy policy = new RbacMutationPolicy(permissionMapper, rolePermissionMapper);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                RolePermission.class);
    }

    @Test
    @DisplayName("普通角色管理员不能创建或改写 super-admin")
    void reservedRole_rejectedForOrdinaryAdmin() {
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("role:add", "role:update"));
            assertThatThrownBy(() -> policy.assertCanCreateRole("super-admin"))
                    .isInstanceOf(BusinessException.class);
            assertThatThrownBy(() -> policy.assertCanMutateRole(role(1L, "super-admin")))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    @DisplayName("超级管理员可管理 super-admin")
    void reservedRole_allowedForSuperAdmin() {
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, true, List.of("*"));
            assertThatCode(() -> policy.assertCanCreateRole("super-admin")).doesNotThrowAnyException();
            assertThatCode(() -> policy.assertCanMutateRole(role(1L, "super-admin")))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("通配符权限码不能通过权限管理创建")
    void wildcardPermissionCode_rejected() {
        assertThatThrownBy(() -> policy.assertPermissionCodeAllowed("*"))
                .isInstanceOf(BusinessException.class);
        assertThatCode(() -> policy.assertPermissionCodeAllowed("host:list"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("只能授予当前用户已有的权限")
    void permissionGrant_subsetEnforced() {
        when(permissionMapper.selectBatchIds(any())).thenReturn(
                List.of(permission(10L, "host:list")), List.of(permission(11L, "host:delete")));
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("role:assign", "host:list"));
            assertThatCode(() -> policy.assertPermissionIdsAssignable(List.of(10L)))
                    .doesNotThrowAnyException();
            assertThatThrownBy(() -> policy.assertPermissionIdsAssignable(List.of(11L)))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    @DisplayName("超级管理员授予权限不查询自身权限集合")
    void permissionGrant_superAdminBypassesSubset() {
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, true, List.of("*"));
            assertThatCode(() -> policy.assertPermissionIdsAssignable(List.of(11L)))
                    .doesNotThrowAnyException();
            verifyNoInteractions(permissionMapper);
        }
    }

    @Test
    @DisplayName("空权限列表不触发授权查询")
    void emptyPermissionGrant_noop() {
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("role:assign"));
            assertThatCode(() -> policy.assertPermissionIdsAssignable(List.of()))
                    .doesNotThrowAnyException();
            verifyNoInteractions(permissionMapper);
        }
    }

    @Test
    @DisplayName("分配角色时校验角色权限不超过自身权限")
    void roleGrant_subsetEnforced() {
        when(rolePermissionMapper.selectList(any())).thenReturn(List.of(link(2L, 10L)));
        when(permissionMapper.selectBatchIds(any())).thenReturn(
                List.of(permission(10L, "host:list")), List.of(permission(11L, "host:delete")));
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("user:assign", "host:list"));
            assertThatCode(() -> policy.assertRolesAssignable(List.of(role(2L, "teacher"))))
                    .doesNotThrowAnyException();
            assertThatThrownBy(() -> policy.assertRolesAssignable(List.of(role(3L, "auditor"))))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    @DisplayName("普通角色管理员不能分配 super-admin")
    void reservedRoleGrant_rejected() {
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("user:assign", "*"));
            assertThatThrownBy(() -> policy.assertRolesAssignable(List.of(role(1L, "super-admin"))))
                    .isInstanceOf(BusinessException.class);
            verifyNoInteractions(rolePermissionMapper);
        }
    }

    @Test
    @DisplayName("普通角色即使误带通配符也不能继续授权")
    void ordinaryRoleWithWildcardCannotGrantPermissions() {
        when(permissionMapper.selectBatchIds(any())).thenReturn(List.of(permission(10L, "host:list")));
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("role:assign", "*"));
            assertThatThrownBy(() -> policy.assertPermissionIdsAssignable(List.of(10L)))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    @DisplayName("无法读取当前权限时拒绝授权")
    void permissionLookupFailure_failClosed() {
        when(permissionMapper.selectBatchIds(any())).thenReturn(List.of(permission(10L, "host:list")));
        try (var stp = mockStatic(StpUtil.class)) {
            login(stp, false, List.of("role:assign"));
            stp.when(StpUtil::getPermissionList).thenThrow(new IllegalStateException("sa down"));
            assertThatThrownBy(() -> policy.assertPermissionIdsAssignable(List.of(10L)))
                    .isInstanceOf(BusinessException.class);
        }
    }

    private void login(org.mockito.MockedStatic<StpUtil> stp, boolean superAdmin, List<String> codes) {
        stp.when(StpUtil::isLogin).thenReturn(true);
        stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(superAdmin);
        stp.when(StpUtil::getPermissionList).thenReturn(codes);
    }

    private Role role(Long id, String code) {
        Role role = new Role();
        role.setId(id);
        role.setCode(code);
        return role;
    }

    private Permission permission(Long id, String code) {
        Permission permission = new Permission();
        permission.setId(id);
        permission.setCode(code);
        return permission;
    }

    private RolePermission link(Long roleId, Long permissionId) {
        RolePermission link = new RolePermission();
        link.setRoleId(roleId);
        link.setPermissionId(permissionId);
        return link;
    }
}
