package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.UserConvertMapper;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.entity.UserRole;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.UserRoleMapper;
import io.github.kevin.codify.security.RbacMutationPolicy;
import io.github.kevin.codify.service.RefreshTokenService;
import io.github.kevin.codify.web.dto.req.UserUpdateRequest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@DisplayName("用户角色分配防提权接入")
class UserServiceRoleAssignmentTest {

    private final UserMapper userMapper = mock(UserMapper.class);
    private final UserRoleMapper userRoleMapper = mock(UserRoleMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final RbacMutationPolicy policy = mock(RbacMutationPolicy.class);
    private final UserServiceImpl service = new UserServiceImpl(
            userMapper,
            userRoleMapper,
            roleMapper,
            mock(OrganizationMapper.class),
            mock(UserConvertMapper.class),
            mock(BCryptPasswordEncoder.class),
            mock(RefreshTokenService.class),
            policy);

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(5L);
        when(userMapper.selectById(5L)).thenReturn(user);
    }

    @Test
    @DisplayName("角色超出授权范围时拒绝，且不删除或写入用户角色")
    void disallowedRoleRejectedBeforeMutation() {
        Role role = new Role();
        role.setId(9L);
        role.setCode("super-admin");
        when(roleMapper.selectBatchIds(List.of(9L))).thenReturn(List.of(role));
        doThrow(new BusinessException(ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertRolesAssignable(List.of(role));

        assertThatThrownBy(() -> service.assignRoles(5L, List.of(9L)))
                .isInstanceOf(BusinessException.class);

        verify(userRoleMapper, never()).delete(any());
        verify(userRoleMapper, never()).insert(any(UserRole.class));
    }

    @Test
    @DisplayName("非授权管理员不能替换受保护超级管理员的角色")
    void assignRolesRejectsProtectedSuperAdminBeforeMutation() {
        givenTargetHasSuperAdminRole();

        assertThatThrownBy(() -> service.assignRoles(5L, List.of(9L)))
                .isInstanceOf(BusinessException.class);

        verify(roleMapper).selectBatchIds(List.of(9L));
        verify(userRoleMapper, never()).delete(any());
        verify(userRoleMapper, never()).insert(any(UserRole.class));
    }

    @Test
    @DisplayName("非授权管理员不能修改受保护超级管理员")
    void updateRejectsProtectedSuperAdminBeforeMutation() {
        givenTargetHasSuperAdminRole();

        assertThatThrownBy(() -> service.update(5L, new UserUpdateRequest()))
                .isInstanceOf(BusinessException.class);

        verify(userMapper, never()).updateById(any(User.class));
    }

    @Test
    @DisplayName("非授权管理员不能删除受保护超级管理员")
    void deleteRejectsProtectedSuperAdminBeforeMutation() {
        givenTargetHasSuperAdminRole();

        assertThatThrownBy(() -> service.delete(5L))
                .isInstanceOf(BusinessException.class);

        verify(userMapper, never()).deleteById(any(Long.class));
        verify(userRoleMapper, never()).delete(any());
    }

    @Test
    @DisplayName("清空角色不查询角色权限，直接删除旧关联")
    void emptyRolesBypassRoleLookupAndClearAssignments() {
        service.assignRoles(5L, List.of());

        verify(roleMapper, never()).selectBatchIds(any());
        verify(policy).assertRolesAssignable(List.of());
        verify(userRoleMapper).delete(any());
    }

    private void givenTargetHasSuperAdminRole() {
        Role superAdmin = new Role();
        superAdmin.setId(9L);
        superAdmin.setCode("super-admin");
        UserRole link = new UserRole();
        link.setUserId(5L);
        link.setRoleId(9L);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link));
        when(roleMapper.selectBatchIds(List.of(9L))).thenReturn(List.of(superAdmin));
        doThrow(new BusinessException(ApiCode.FORBIDDEN, "denied"))
                .when(policy).assertRolesAssignable(List.of(superAdmin));
    }
}
