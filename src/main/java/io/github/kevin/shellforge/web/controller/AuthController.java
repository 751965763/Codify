package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证控制器：真实 Sa-Token 登录 / 登出。
 *
 * <p>登录成功后签发 JWT（{@code Authorization: Bearer <jwt>}），后续请求需携带该令牌。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final BCryptPasswordEncoder passwordEncoder;

    /**
     * 登录：校验用户名/密码（BCrypt），成功后写入登录态并下发 token。
     */
    @OperationLog(type = OperTypeEnum.LOGIN, value = "用户登录", menuName = "系统登录")
    @PostMapping("/auth/login")
    public R<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        User user = userService.getByUsername(request.getUsername());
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

    /**
     * 登出：注销当前登录态。
     */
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
}
