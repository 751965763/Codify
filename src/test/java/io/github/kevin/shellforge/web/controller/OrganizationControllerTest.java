package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.common.GlobalExceptionHandler;
import io.github.kevin.shellforge.service.OrganizationService;
import io.github.kevin.shellforge.web.dto.OrganizationDTO;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.method.HandlerMethod;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 组织管理控制器测试（领域：Sa-Token 权限 + standalone MockMvc）。
 *
 * <p>Spring Boot 4.1.0 已移除 {@code @WebMvcTest}/{@code @MockBean}，本测试沿用项目已验证的
 * 技术：{@code @ExtendWith(MockitoExtension)} + {@code @Mock} + {@code MockMvcBuilders.standaloneSetup}，
 * 配合 {@code SaTokenContextMockUtil} 与 {@code mockStatic(StpUtil.class)} 桩接鉴权。拦截器关闭注解模式
 * （{@code isAnnotation(false)}），改为在 auth 函数中读取控制器方法上的 {@code @SaCheckPermission} 并显式
 * 调用被 mockStatic 桩接的静态 {@link StpUtil#checkPermission}，从而在无真实 Sa-Token 运行时精确复现生产
 * {@link io.github.kevin.shellforge.config.SaTokenConfig} 的登录 + 权限码校验链路。
 *
 * <p>覆盖：①具 {@code organization:list} 权限 {@code GET /api/organizations} 返回 200 + 分页数据；
 * ②具 {@code organization:add} 权限 {@code POST /api/organizations} 返回 200；
 * ③无 {@code organization:list} 权限时被拦截（控制器未执行）。
 */
@DisplayName("OrganizationController：Sa-Token 权限 + standalone MockMvc")
@ExtendWith(MockitoExtension.class)
class OrganizationControllerTest {

    @Mock
    private OrganizationService organizationService;

    private MockMvc mockMvc;
    private MockedStatic<StpUtil> stp;

    @BeforeEach
    void openMock() {
        stp = mockStatic(StpUtil.class);
        // 提供可工作的 Sa-Token 上下文（非 null 且 request/response/storage 可访问）。
        SaTokenContextMockUtil.setMockContext();
        OrganizationController controller = new OrganizationController(organizationService);
        // 关闭注解鉴权：standalone MockMvc 下注解会走真实 StpLogic（读取真实 loginId/权限源），mock 环境无法满足。
        // 改为在 auth 函数中读取方法声明的 @SaCheckPermission 并显式调用被桩接的静态 StpUtil.checkPermission。
        SaInterceptor interceptor = new SaInterceptor(handler -> {
                    StpUtil.checkLogin();
                    if (handler instanceof HandlerMethod hm) {
                        SaCheckPermission ann = hm.getMethodAnnotation(SaCheckPermission.class);
                        if (ann != null) {
                            for (String perm : ann.value()) {
                                StpUtil.checkPermission(perm);
                            }
                        }
                    }
                })
                .isAnnotation(false);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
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

    private OrganizationDTO dto(Long id, String name, String code) {
        OrganizationDTO d = new OrganizationDTO();
        d.setId(id);
        d.setName(name);
        d.setCode(code);
        d.setUserCount(0L);
        return d;
    }

    @Test
    @DisplayName("GET /api/organizations 具 organization:list 权限返回 200 + 分页数据")
    void list_withPermission_returnsPaged() throws Exception {
        Page<OrganizationDTO> page = new Page<>(1, 20);
        page.setRecords(List.of(dto(1L, "研发部", "rd")));
        page.setTotal(1);
        when(organizationService.page(any(), anyLong(), anyLong())).thenReturn(page);

        mockMvc.perform(get("/api/organizations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].name").value("研发部"))
                .andExpect(jsonPath("$.data.records[0].code").value("rd"));
        verify(organizationService).page(any(), anyLong(), anyLong());
    }

    @Test
    @DisplayName("POST /api/organizations 具 organization:add 权限返回 200")
    void create_withPermission_returnsOk() throws Exception {
        when(organizationService.create(any())).thenReturn(dto(1L, "研发部", "rd"));

        mockMvc.perform(post("/api/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"name\":\"研发部\",\"code\":\"rd\",\"description\":\"x\",\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value("研发部"));
        verify(organizationService).create(any());
    }

    @Test
    @DisplayName("GET /api/organizations 无 organization:list 权限被拦截（控制器未执行）")
    void list_withoutPermission_blocked() throws Exception {
        // checkPermission 为 void 静态方法，缺权限时抛 NotPermissionException，拦截器据此拒绝请求。
        // 断言“控制器未被执行”（organizationService.page 不被调用）即为拦截生效。
        stp.when(() -> StpUtil.checkPermission("organization:list"))
                .thenThrow(new NotPermissionException("organization:list"));

        mockMvc.perform(get("/api/organizations")).andExpect(status().isOk());
        verify(organizationService, never()).page(any(), anyLong(), anyLong());
    }
}
