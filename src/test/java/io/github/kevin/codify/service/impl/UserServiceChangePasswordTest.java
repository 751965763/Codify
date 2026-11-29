package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import io.github.kevin.codify.web.dto.resp.UserDTO;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@DisplayName("用户改密后的刷新令牌撤销")
@ExtendWith(MockitoExtension.class)
class UserServiceChangePasswordTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private UserRoleMapper userRoleMapper;
    @Mock
    private RoleMapper roleMapper;
    @Mock
    private OrganizationMapper organizationMapper;
    @Mock
    private UserConvertMapper userConvertMapper;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private RbacMutationPolicy rbacMutationPolicy;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl(userMapper, userRoleMapper, roleMapper, organizationMapper,
                userConvertMapper, passwordEncoder, refreshTokenService, rbacMutationPolicy);
    }

    @Test
    @DisplayName("密码更新成功后撤销该用户全部刷新令牌")
    void changePasswordRevokesAllTokensAfterSuccessfulUpdate() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));
        when(userMapper.updateById(any(User.class))).thenReturn(1);

        service.changePassword(1L, "old-password", "new-password");

        ArgumentCaptor<User> updateCaptor = ArgumentCaptor.forClass(User.class);
        InOrder order = inOrder(userMapper, refreshTokenService);
        order.verify(userMapper).updateById(updateCaptor.capture());
        order.verify(refreshTokenService).revokeAll(1L);
        User update = updateCaptor.getValue();
        assertThat(update.getId()).isEqualTo(1L);
        assertThat(passwordEncoder.matches("new-password", update.getPasswordEnc())).isTrue();
        assertThat(passwordEncoder.matches("old-password", update.getPasswordEnc())).isFalse();
    }

    @Test
    @DisplayName("旧密码错误时不更新密码、不撤销令牌")
    void changePasswordWithWrongOldPasswordDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));

        assertThatThrownBy(() -> service.changePassword(1L, "wrong-password", "new-password"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("旧密码不正确")
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ApiCode.VALIDATION_ERROR));

        verify(userMapper, never()).updateById(any(User.class));
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("新旧密码相同时不更新密码、不撤销令牌")
    void changePasswordWithSamePasswordDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));

        assertThatThrownBy(() -> service.changePassword(1L, "old-password", "old-password"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("新密码不能与旧密码相同")
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ApiCode.VALIDATION_ERROR));

        verify(userMapper, never()).updateById(any(User.class));
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("用户不存在时不更新密码、不撤销令牌")
    void changePasswordForMissingUserDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(null);

        assertThatThrownBy(() -> service.changePassword(1L, "old-password", "new-password"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("用户不存在: id=1")
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ApiCode.NOT_FOUND));

        verify(userMapper, never()).updateById(any(User.class));
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("密码更新影响 0 行时不撤销令牌")
    void changePasswordWithZeroUpdatedRowsDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));
        when(userMapper.updateById(any(User.class))).thenReturn(0);

        assertThatThrownBy(() -> service.changePassword(1L, "old-password", "new-password"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("密码修改失败")
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ApiCode.VALIDATION_ERROR));

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("密码更新抛异常时不撤销令牌")
    void changePasswordWithPersistenceFailureDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));
        IllegalStateException failure = new IllegalStateException("database unavailable");
        when(userMapper.updateById(any(User.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.changePassword(1L, "old-password", "new-password"))
                .isSameAs(failure);

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("管理员重置密码成功后撤销该用户全部刷新令牌")
    void adminResetPasswordRevokesAllTokensAfterSuccessfulUpdate() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));
        when(userMapper.updateById(any(User.class))).thenReturn(1);

        String temp = service.resetPasswordByAdmin(1L, "temporary-password");

        assertThat(temp).isEqualTo("temporary-password");
        InOrder order = inOrder(userMapper, refreshTokenService);
        order.verify(userMapper).updateById(any(User.class));
        order.verify(refreshTokenService).revokeAll(1L);
    }

    @Test
    @DisplayName("管理员重置密码影响 0 行时不撤销令牌")
    void adminResetPasswordWithZeroUpdatedRowsDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));
        when(userMapper.updateById(any(User.class))).thenReturn(0);

        assertThatThrownBy(() -> service.resetPasswordByAdmin(1L, "temporary-password"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("密码重置失败");

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("管理员重置密码持久化异常时不撤销令牌")
    void adminResetPasswordWithPersistenceFailureDoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(userWithPassword("old-password"));
        IllegalStateException failure = new IllegalStateException("database unavailable");
        when(userMapper.updateById(any(User.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.resetPasswordByAdmin(1L, "temporary-password"))
                .isSameAs(failure);

        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @DisplayName("普通更新密码成功后撤销该用户全部刷新令牌")
    void updatePasswordRevokesAllTokensAfterSuccessfulUpdate() {
        User target = userWithPassword("old-password");
        when(userMapper.selectById(1L)).thenReturn(target);
        when(userMapper.updateById(any(User.class))).thenReturn(1);
        UserDTO dto = new UserDTO();
        dto.setId(1L);
        when(userConvertMapper.toDTO(target)).thenReturn(dto);
        UserUpdateRequest request = new UserUpdateRequest();
        request.setPassword("new-password");

        service.update(1L, request);

        InOrder order = inOrder(userMapper, refreshTokenService);
        order.verify(userMapper).updateById(target);
        order.verify(refreshTokenService).revokeAll(1L);
        assertThat(passwordEncoder.matches("new-password", target.getPasswordEnc())).isTrue();
    }

    @Test
    @DisplayName("管理员不能重置受保护的超级管理员密码")
    void adminResetPasswordRejectsProtectedSuperAdminBeforeMutation() {
        User target = userWithPassword("old-password");
        Role superAdmin = new Role();
        superAdmin.setId(9L);
        superAdmin.setCode("super-admin");
        UserRole link = new UserRole();
        link.setUserId(1L);
        link.setRoleId(9L);
        when(userMapper.selectById(1L)).thenReturn(target);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(link));
        when(roleMapper.selectBatchIds(List.of(9L))).thenReturn(List.of(superAdmin));
        doThrow(new BusinessException(ApiCode.FORBIDDEN, "denied"))
                .when(rbacMutationPolicy).assertRolesAssignable(List.of(superAdmin));

        assertThatThrownBy(() -> service.resetPasswordByAdmin(1L, "temporary-password"))
                .isInstanceOf(BusinessException.class);

        assertThat(target.getPasswordEnc()).isNotEqualTo("temporary-password");
        verify(userMapper, never()).updateById(any(User.class));
        verifyNoInteractions(refreshTokenService);
    }

    private User userWithPassword(String rawPassword) {
        User user = new User();
        user.setId(1L);
        user.setUsername("student");
        user.setStatus(1);
        user.setPasswordEnc(passwordEncoder.encode(rawPassword));
        return user;
    }
}
