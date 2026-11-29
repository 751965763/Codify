package io.github.kevin.codify.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.service.RefreshTokenService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@DisplayName("刷新访问令牌：Cookie 轮换与用户状态门禁")
@ExtendWith(MockitoExtension.class)
class AuthControllerRefreshTest {

    @Mock
    private UserService userService;

    @Mock
    private RefreshTokenService refreshTokenService;

    private MockMvc mockMvc;
    private MockedStatic<StpUtil> stp;

    @BeforeEach
    void setUp() {
        AuthController controller = new AuthController(
                userService, mock(BCryptPasswordEncoder.class), refreshTokenService);
        ReflectionTestUtils.setField(controller, "refreshTokenHours", 24);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        stp = mockStatic(StpUtil.class);
    }

    @AfterEach
    void tearDown() {
        stp.close();
    }

    @Test
    @DisplayName("有效刷新令牌签发带 HttpOnly/SameSite/Path/Max-Age 的新 Cookie")
    void refreshWithActiveUserReturnsExpectedCookieAttributesAndNewTokens() throws Exception {
        when(refreshTokenService.rotateAndIssue("old-refresh"))
                .thenReturn(new RefreshTokenService.RotationResult(42L, "new-refresh"));
        when(userService.getUserDTOById(42L)).thenReturn(user(1));
        stp.when(StpUtil::getTokenValue).thenReturn("new-access-token");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie(AuthController.REFRESH_COOKIE, "old-refresh")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.SUCCESS))
                .andExpect(jsonPath("$.data.accessToken").value("new-access-token"))
                .andReturn();

        String cookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith(AuthController.REFRESH_COOKIE + "=new-refresh;")
                .contains("Path=/api/v1/auth", "Max-Age=86400", "Expires=", "HttpOnly", "SameSite=Lax")
                .doesNotContain("Secure");
        verify(refreshTokenService).rotateAndIssue("old-refresh");
        verify(userService).getUserDTOById(42L);
        verify(refreshTokenService, never()).issue(anyLong());
        stp.verify(() -> StpUtil.login(42L));
    }

    @Test
    @DisplayName("无效刷新令牌返回 401 并清除 Cookie，不登录也不签发")
    void refreshWithInvalidTokenClearsCookieWithoutLoginOrIssue() throws Exception {
        when(refreshTokenService.rotateAndIssue("invalid-refresh")).thenReturn(null);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie(AuthController.REFRESH_COOKIE, "invalid-refresh")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ApiCode.UNAUTHORIZED))
                .andReturn();

        assertClearCookie(result.getResponse());
        verifyNoInteractions(userService);
        verify(refreshTokenService, never()).issue(anyLong());
        stp.verify(() -> StpUtil.login(anyLong()), never());
    }

    @ParameterizedTest
    @MethodSource("inactiveUsers")
    @DisplayName("禁用、状态为空或不存在的用户返回 401 并清 Cookie，不登录也不签发")
    void refreshRejectsInactiveOrMissingUser(String scenario, UserDTO user) throws Exception {
        when(refreshTokenService.rotateAndIssue("old-refresh"))
                .thenReturn(new RefreshTokenService.RotationResult(42L, "new-refresh"));
        when(userService.getUserDTOById(42L)).thenReturn(user);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new jakarta.servlet.http.Cookie(AuthController.REFRESH_COOKIE, "old-refresh")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ApiCode.UNAUTHORIZED))
                .andReturn();

        assertThat(scenario).isNotBlank();
        assertClearCookie(result.getResponse());
        verify(refreshTokenService).revokeAll(42L);
        verify(refreshTokenService, never()).issue(anyLong());
        stp.verify(() -> StpUtil.login(anyLong()), never());
    }

    private static Stream<Arguments> inactiveUsers() {
        return Stream.of(
                Arguments.of("disabled", user(0)),
                Arguments.of("unexpected-status", user(2)),
                Arguments.of("null-status", user(null)),
                Arguments.of("missing", null));
    }

    private static UserDTO user(Integer status) {
        UserDTO user = new UserDTO();
        user.setId(42L);
        user.setUsername("student");
        user.setStatus(status);
        return user;
    }

    private void assertClearCookie(MockHttpServletResponse response) {
        String cookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith(AuthController.REFRESH_COOKIE + "=;")
                .contains("Path=/api/v1/auth", "Max-Age=0", "Expires=", "HttpOnly", "SameSite=Lax")
                .doesNotContain("Secure");
    }
}
