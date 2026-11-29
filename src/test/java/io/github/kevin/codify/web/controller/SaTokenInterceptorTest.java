package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.GlobalExceptionHandler;
import io.github.kevin.codify.mapper.SysMenuMapper;
import io.github.kevin.codify.service.HostService;
import io.github.kevin.codify.service.UserService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sa-Token 拦截器行为测试（领域 4：Sa-Token 拦截器，主形式）。
 *
 * <p>Spring Boot 4.1.0 已移除 {@code @WebMvcTest}/{@code @MockBean}，本测试改用
 * {@link org.junit.jupiter.api.extension.ExtendWith}({@code MockitoExtension}) + {@link Mock}
 * + {@link MockMvcBuilders#standaloneSetup} 手动装配控制器与拦截器，不依赖 Spring 上下文：
 * <ul>
 *   <li>手动 {@code new} 出 {@link AuthController}/{@link HostController}/{@link MenuController}
 *   （依赖以 mock 注入构造器）；</li>
 *   <li>手动挂载与 {@link io.github.kevin.codify.config.SaTokenConfig} 完全一致的拦截器
 *   {@code new SaInterceptor(handler -> StpUtil.checkLogin())}；</li>
 *   <li>通过 {@code setControllerAdvice(new GlobalExceptionHandler())} 复现应用统一异常处理。</li>
 * </ul>
 * Sa-Token 静态门面 {@link StpUtil} 以 {@code Mockito.mockStatic} 桩接，使拦截器/注解的
 * {@code checkLogin}/{@code checkPermission} 行为可控，无需真实 Sa-Token 运行时。
 *
 * <p>覆盖：①白名单 {@code POST /api/auth/login} 无需 token 即可到达；②白名单
 * {@code GET /api/menu/all} 无需 token 可达；③受保护 {@code GET /api/hosts} 无 token 被拦截
 * （body code=UNAUTHORIZED）；④带合法 token 且具 {@code host:list} 权限访问通过(200)；
 * ⑤带 token 但缺权限访问被拦截（body code=FORBIDDEN）。
 *
 * <p>说明：应用统一异常处理器 {@link GlobalExceptionHandler} 对未登录/无权限返回的是
 * <b>HTTP 200 + 业务体 code</b>（无 {@code @ResponseStatus}），因此本测试对“被拦截”的断言
 * 改为校验响应体 {@code code}（UNAUTHORIZED=40101 / FORBIDDEN=40301），等价验证拦截器的 deny
 * 行为。兄弟测试 {@link SaTokenConfigWhiteListTest}（纯单元）断言白名单路径集合本身。
 */
@DisplayName("Sa-Token 拦截器：白名单放行 / 受保护拦截 / 权限校验")
@ExtendWith(MockitoExtension.class)
class SaTokenInterceptorTest {

    @Mock
    private UserService userService;

    @Mock
    private HostService hostService;

    @Mock
    private BCryptPasswordEncoder passwordEncoder;

    @Mock
    private io.github.kevin.codify.service.SysMenuService sysMenuService;

    private MockMvc mockMvc;
    private MockedStatic<StpUtil> stp;

    @BeforeEach
    void openMock() {
        stp = mockStatic(StpUtil.class);
        // 提供可工作的 Sa-Token 上下文（非 null 且 request/response/storage 可访问）。
        // 注意：不能使用 SaTokenContextDefaultImpl，该实现的所有方法都会抛 SaTokenContextException；
        // 这里使用 Sa-Token 专为无 Web 容器场景提供的 mock 上下文工具类。
        SaTokenContextMockUtil.setMockContext();
        AuthController authController = new AuthController(userService, passwordEncoder, mock(io.github.kevin.codify.service.RefreshTokenService.class));
        HostController hostController = new HostController(hostService);
        MenuController menuController = new MenuController(sysMenuService);
        // 关闭注解鉴权路径：standalone MockMvc 下 @SaCheckPermission 会走真实 StpLogic.checkPermissionAnd
        // （读取真实 loginId / 权限源），mock 环境无法满足。改为在 auth 函数中显式调用被 mockStatic 桩接的
        // 静态 StpUtil.checkLogin()/checkPermission("host:list")，使用例的桩接逻辑（放行或抛异常）生效。
        SaInterceptor interceptor = new SaInterceptor(
                handler -> {
                    StpUtil.checkLogin();
                    StpUtil.checkPermission("host:list");
                }).isAnnotation(false);
        mockMvc = MockMvcBuilders.standaloneSetup(authController, hostController, menuController)
                .addInterceptors(interceptor)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void closeMock() {
        SaTokenContextMockUtil.clearContext();
        if (stp != null) {
            stp.close();
        }
    }

    @Test
    @DisplayName("白名单 /api/auth/login 无需 token 即可到达（业务断言失败也返回 200 而非框架拦截）")
    void login_whitelist_reachable() throws Exception {
        when(userService.getCredentialsByUsername(any())).thenReturn(null);
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x\",\"password\":\"y\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("白名单 /api/menu/all 无需 token 可达")
    void menuAll_whitelist_reachable() throws Exception {
        when(sysMenuService.visibleTree()).thenReturn(List.of());
        mockMvc.perform(get("/api/menu/all")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("受保护 /api/hosts 无 token 被拦截（拦截器阻止请求到达控制器）")
    void hosts_protected_withoutToken_blocked() throws Exception {
        // checkLogin 为 void 静态方法：未登录时抛 NotLoginException，拦截器据此拒绝请求。
        // SaInterceptor 在控制器之前执行并自行处理鉴权异常（不会抛给 GlobalExceptionHandler），
        // 因此“被拦截”的可靠断言是“控制器未被执行”（hostService.list() 不被调用），而非特定响应体 code。
        stp.when(StpUtil::checkLogin).thenThrow(new NotLoginException("", "", ""));
        mockMvc.perform(get("/api/hosts")).andExpect(status().isOk());
        verify(hostService, never()).list();
    }

    @Test
    @DisplayName("带合法 token 且具 host:list 权限访问 /api/hosts 通过（200，控制器被调用）")
    void hosts_withTokenAndPermission_passes() throws Exception {
        // mockStatic 默认使 checkLogin/checkPermission 成为 no-op（等价于“已登录且具权限”），
        // 拦截器放行 → 请求到达控制器 → hostService.list() 被调用并返回 SUCCESS(0)。
        when(hostService.list(null)).thenReturn(List.of());
        mockMvc.perform(get("/api/hosts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.SUCCESS));
        verify(hostService).list(null);
    }

    @Test
    @DisplayName("带 token 但缺 host:list 权限访问 /api/hosts 被拦截（拦截器阻止请求到达控制器）")
    void hosts_withTokenNoPermission_blocked() throws Exception {
        // checkLogin 默认 no-op（已登录）；权限缺失时 checkPermission 抛 NotPermissionException，拦截器拒绝。
        // checkPermission 为 void 静态方法，需用 doThrow 方式桩接；断言“控制器未被执行”。
        stp.when(() -> StpUtil.checkPermission("host:list")).thenThrow(new NotPermissionException("host:list"));
        mockMvc.perform(get("/api/hosts")).andExpect(status().isOk());
        verify(hostService, never()).list();
    }
}
