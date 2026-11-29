package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.RefreshTokenService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.UserCredentialsDTO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证控制器：Sa-Token 登录 / 登出 + Sprint 1 主站令牌策略。
 *
 * <p>FR-01-02 / FR-02-08 令牌策略：
 * <ul>
 *   <li>访问令牌：Sa-Token JWT（{@code Authorization: Bearer <jwt>}），
 *       有效期 30 分钟（sa-token.timeout=1800），前端仅保存在内存（Pinia），
 *       不落 localStorage，预览子域永远读不到。</li>
 *   <li>刷新令牌：{@code HttpOnly; SameSite=Lax; Path=/api/v1/auth} Cookie，
 *       默认 7 天，服务端仅存 SHA-256 摘要，刷新即轮换。</li>
 * </ul>
 * 旧端点 /api/auth/* 保持兼容（仅签发访问令牌）。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {

    /** 刷新令牌 Cookie 名（path 限定在刷新端点，不随业务请求发送）。 */
    public static final String REFRESH_COOKIE = "codify_refresh";

    private final UserService userService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    /** 刷新令牌有效期（小时），默认 7 天。 */
    @Value("${codify.auth.refresh-token-hours:168}")
    private int refreshTokenHours;

    /**
     * 登录：校验用户名/密码（BCrypt），成功后写入登录态并下发 token。
     */
    @OperationLog(type = OperTypeEnum.LOGIN, value = "用户登录", menuName = "系统登录")
    @PostMapping("/auth/login")
    public R<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        UserCredentialsDTO user = userService.getCredentialsByUsername(request.getUsername());
        if (user == null || user.getStatus() == null || user.getStatus() == 0) {
            return R.fail(ApiCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordEnc())) {
            return R.fail(ApiCode.UNAUTHORIZED, "用户名或密码错误");
        }
        StpUtil.login(user.getId());
        userService.updateLastLogin(user.getId());
        return R.ok(new LoginResult(StpUtil.getTokenValue()));
    }

    // ===================== Sprint 1：/api/v1 主站令牌策略 =====================

    /**
     * 登录（v1）：签发 30 分钟访问令牌 + HttpOnly 刷新 Cookie。
     */
    @OperationLog(type = OperTypeEnum.LOGIN, value = "用户登录", menuName = "系统登录")
    @PostMapping("/v1/auth/login")
    public ResponseEntity<R<LoginResult>> loginV1(@Valid @RequestBody LoginRequest request) {
        UserCredentialsDTO user = userService.getCredentialsByUsername(request.getUsername());
        if (user == null || user.getStatus() == null || user.getStatus() == 0) {
            return ResponseEntity.status(401)
                    .body(R.fail(ApiCode.UNAUTHORIZED, "用户名或密码错误"));
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordEnc())) {
            return ResponseEntity.status(401)
                    .body(R.fail(ApiCode.UNAUTHORIZED, "用户名或密码错误"));
        }
        StpUtil.login(user.getId());
        userService.updateLastLogin(user.getId());
        String refresh = refreshTokenService.issue(user.getId());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(refresh, (int) Duration.ofHours(refreshTokenHours).toSeconds()))
                .body(R.ok(new LoginResult(StpUtil.getTokenValue())));
    }

    /**
     * 刷新访问令牌（v1）：校验 Cookie 中的刷新令牌并轮换。
     *
     * <p>请求凭 Cookie 完成（HttpOnly），无需任何请求头令牌。
     */
    @OperationLog(type = OperTypeEnum.OTHER, value = "刷新访问令牌", menuName = "系统登录")
    @PostMapping("/v1/auth/refresh")
    public ResponseEntity<R<LoginResult>> refresh(
            @CookieValue(value = REFRESH_COOKIE, required = false) String refreshCookie) {
        RefreshTokenService.RotationResult rotation = refreshTokenService.rotateAndIssue(refreshCookie);
        if (rotation == null) {
            return ResponseEntity.status(401)
                    .header(HttpHeaders.SET_COOKIE, clearRefreshCookie())
                    .body(R.fail(ApiCode.UNAUTHORIZED, "刷新令牌无效或已过期，请重新登录"));
        }
        UserDTO user = userService.getUserDTOById(rotation.userId());
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            refreshTokenService.revokeAll(rotation.userId());
            return ResponseEntity.status(401)
                    .header(HttpHeaders.SET_COOKIE, clearRefreshCookie())
                    .body(R.fail(ApiCode.UNAUTHORIZED, "用户不存在或已禁用，请重新登录"));
        }
        StpUtil.login(rotation.userId());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(rotation.refreshToken(),
                        (int) Duration.ofHours(refreshTokenHours).toSeconds()))
                .body(R.ok(new LoginResult(StpUtil.getTokenValue())));
    }

    /**
     * 注销（v1）：注销登录态、撤销全部刷新令牌并清除 Cookie。
     */
    @OperationLog(type = OperTypeEnum.OTHER, value = "注销登录", menuName = "系统登录")
    @PostMapping("/v1/auth/logout")
    public ResponseEntity<R<Void>> logoutV1(
            @CookieValue(value = REFRESH_COOKIE, required = false) String refreshCookie) {
        if (StpUtil.isLogin()) {
            refreshTokenService.revokeAll(StpUtil.getLoginIdAsLong());
        }
        StpUtil.logout();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearRefreshCookie())
                .body(R.ok());
    }

    /**
     * 登出：注销当前登录态。
     */
    @OperationLog(type = OperTypeEnum.OTHER, value = "注销登录", menuName = "系统登录")
    @PostMapping("/auth/logout")
    public R<Void> logout() {
        StpUtil.logout();
        return R.ok();
    }

    /**
     * 当前登录用户的权限码列表（前端按钮/菜单显隐用）。
     *
     * <p>该端点位于白名单（免登录拦截），未登录时返回空列表。
     */
    @GetMapping("/auth/codes")
    public R<List<String>> codes() {
        List<String> codes = StpUtil.isLogin() ? StpUtil.getPermissionList() : List.of();
        return R.ok(codes);
    }

    /** 登录请求体。 */
    @Getter
    @Setter
    public static class LoginRequest {

        @NotBlank(message = "用户名不能为空")
        private String username;

        @NotBlank(message = "密码不能为空")
        private String password;
    }

    /** 登录响应：字段名 accessToken 对齐 vben {@code LoginResult.accessToken}。 */
    @Getter
    @Setter
    public static class LoginResult {

        private String accessToken;

        public LoginResult(String accessToken) {
            this.accessToken = accessToken;
        }
    }

    /** 构造刷新 Cookie：HttpOnly、SameSite=Lax、Path 限定刷新端点。 */
    private String refreshCookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(false) // 生产 HTTPS 下经配置开启
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(maxAgeSeconds)
                .build()
                .toString();
    }

    /** 清除刷新 Cookie。 */
    private String clearRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(0)
                .build()
                .toString();
    }
}
