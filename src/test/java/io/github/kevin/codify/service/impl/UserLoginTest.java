package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.controller.AuthController;
import io.github.kevin.codify.web.dto.resp.UserCredentialsDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录逻辑单元测试（领域 1：BCrypt 匹配 + Sa-Token 登录）。
 *
 * <p>直接构造 {@code AuthController}（不启 Spring 上下文），以 mock 的 {@link UserService}
 * 与真实 {@link BCryptPasswordEncoder} 驱动。Sa-Token 的静态门面 {@link StpUtil#login(Object)}
 * 与 {@link StpUtil#getTokenValue()} 通过 {@code Mockito.mockStatic} 桩接（Mockito 5 默认
 * inline mock maker 支持静态方法 mock），避免依赖真实 Sa-Token 运行时。
 *
 * <p>覆盖：①正确密码→BCrypt 匹配通过并触发 {@code StpUtil.login} 且下发 token；
 * ②密码错误→返回 UNAUTHORIZED 且不触发登录；③用户不存在→返回 UNAUTHORIZED 且不抛未捕获异常；
 * ④用户被禁用(status=0)→返回 UNAUTHORIZED。
 */
@DisplayName("AuthController 登录逻辑（BCrypt 匹配 + Sa-Token 登录）")
class UserLoginTest {

    private final UserService userService = mock(UserService.class);
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final AuthController authController = new AuthController(userService, passwordEncoder, mock(io.github.kevin.codify.service.RefreshTokenService.class));

    @BeforeEach
    void reset() {
        org.mockito.Mockito.reset(userService);
    }

    private UserCredentialsDTO user(String plainPassword, Integer status) {
        return new UserCredentialsDTO(1L, "admin", null, status, passwordEncoder.encode(plainPassword));
    }

    private AuthController.LoginRequest request(String username, String password) {
        AuthController.LoginRequest req = new AuthController.LoginRequest();
        req.setUsername(username);
        req.setPassword(password);
        return req;
    }

    @Test
    @DisplayName("正确密码：BCrypt 匹配通过并触发 StpUtil.login，返回 accessToken")
    void login_correctPassword_logsInAndReturnsToken() {
        UserCredentialsDTO u = user("admin123", 1);
        when(userService.getCredentialsByUsername("admin")).thenReturn(u);

        try (var stp = mockStatic(StpUtil.class)) {
            // StpUtil.login 为 void 静态方法，mockStatic 默认 no-op，无需桩；此处仅桩 getTokenValue
            stp.when(StpUtil::getTokenValue).thenReturn("jwt-token-xyz");

            R<AuthController.LoginResult> result = authController.login(request("admin", "admin123"));

            assertThat(result.getCode()).isEqualTo(ApiCode.SUCCESS);
            assertThat(result.getData()).isNotNull();
            assertThat(result.getData().getAccessToken()).isEqualTo("jwt-token-xyz");
            verify(userService).updateLastLogin(1L);
            stp.verify(() -> StpUtil.login(anyLong()));
        }
    }

    @Test
    @DisplayName("错误密码：匹配失败，不触发 StpUtil.login，返回 UNAUTHORIZED")
    void login_wrongPassword_failsWithoutLogin() {
        UserCredentialsDTO u = user("admin123", 1);
        when(userService.getCredentialsByUsername("admin")).thenReturn(u);

        try (var stp = mockStatic(StpUtil.class)) {
            R<AuthController.LoginResult> result = authController.login(request("admin", "wrong"));

            assertThat(result.getCode()).isEqualTo(ApiCode.UNAUTHORIZED);
            stp.verify(() -> StpUtil.login(anyLong()), never());
        }
    }

    @Test
    @DisplayName("用户不存在：返回 UNAUTHORIZED，不抛未捕获异常")
    void login_userNotFound_failsSafely() {
        when(userService.getCredentialsByUsername("nobody")).thenReturn(null);

        try (var stp = mockStatic(StpUtil.class)) {
            R<AuthController.LoginResult> result = authController.login(request("nobody", "x"));

            assertThat(result.getCode()).isEqualTo(ApiCode.UNAUTHORIZED);
            stp.verify(() -> StpUtil.login(anyLong()), never());
        }
    }

    @Test
    @DisplayName("用户被禁用(status=0)：返回 UNAUTHORIZED，不触发登录")
    void login_disabledUser_fails() {
        UserCredentialsDTO u = user("admin123", 0);
        when(userService.getCredentialsByUsername("admin")).thenReturn(u);

        try (var stp = mockStatic(StpUtil.class)) {
            R<AuthController.LoginResult> result = authController.login(request("admin", "admin123"));

            assertThat(result.getCode()).isEqualTo(ApiCode.UNAUTHORIZED);
            stp.verify(() -> StpUtil.login(anyLong()), never());
        }
    }
}
