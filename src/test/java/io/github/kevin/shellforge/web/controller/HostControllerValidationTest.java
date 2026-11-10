package io.github.kevin.shellforge.web.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.GlobalExceptionHandler;
import io.github.kevin.shellforge.entity.AuthType;
import io.github.kevin.shellforge.service.HostService;
import io.github.kevin.shellforge.web.dto.HostCreateRequest;
import io.github.kevin.shellforge.web.dto.HostDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HostController 校验测试：使用 standalone MockMvc 验证统一响应契约。
 *
 * <p>Spring Boot 4.1.0 已移除 {@code @WebMvcTest}/{@code @MockBean}，本测试改用
 * {@link org.junit.jupiter.api.extension.ExtendWith}({@code MockitoExtension}) + {@link Mock}
 * + {@link MockMvcBuilders#standaloneSetup} 手动装配控制器（不依赖 Spring 上下文）；
 * 通过 {@code setControllerAdvice(new GlobalExceptionHandler())} 复现应用统一的异常处理。
 *
 * <p>约定（与应用一致）：校验失败返回 HTTP 200 + 业务体 {@code {code:40000}}；合法创建返回
 * {@code {code:0}} 且 data 不含任何密钥字段。HostService 以 {@link Mock} 桩接
 * （校验发生在进入服务之前）。
 */
@DisplayName("HostController 入参校验与统一响应")
@ExtendWith(MockitoExtension.class)
class HostControllerValidationTest {

    @Mock
    private HostService hostService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        HostController controller = new HostController(hostService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("缺少 ip（@NotBlank）时返回 code=40000")
    void create_missingIp_returnsValidationError() throws Exception {
        HostCreateRequest req = validRequest();
        req.setIp("");

        mockMvc.perform(post("/api/hosts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.VALIDATION_ERROR));
    }

    @Test
    @DisplayName("port 超出范围（70000 > 65535）时返回 code=40000")
    void create_invalidPort_returnsValidationError() throws Exception {
        HostCreateRequest req = validRequest();
        req.setPort(70000);

        mockMvc.perform(post("/api/hosts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.VALIDATION_ERROR));
    }

    @Test
    @DisplayName("PASSWORD 认证但缺少 password 时返回 code=40000")
    void create_missingPassword_returnsValidationError() throws Exception {
        HostCreateRequest req = validRequest();
        req.setAuthType(AuthType.PASSWORD);
        req.setPassword(null);

        mockMvc.perform(post("/api/hosts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.VALIDATION_ERROR));
    }

    @Test
    @DisplayName("合法创建返回 code=0 且 data 不含密钥字段")
    void create_valid_returnsSuccessWithoutSecret() throws Exception {
        HostCreateRequest req = validRequest();
        HostDTO dto = new HostDTO();
        dto.setId(1L);
        dto.setIp("10.0.0.1");
        dto.setPort(22);
        dto.setUsername("root");
        dto.setAuthType(AuthType.PASSWORD);
        dto.setEnabled(true);
        when(hostService.create(any())).thenReturn(dto);

        mockMvc.perform(post("/api/hosts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.SUCCESS))
                .andExpect(jsonPath("$.data.ip").value("10.0.0.1"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.privateKey").doesNotExist())
                .andExpect(jsonPath("$.data.passwordEnc").doesNotExist());
    }

    private HostCreateRequest validRequest() {
        HostCreateRequest r = new HostCreateRequest();
        r.setIp("10.0.0.1");
        r.setPort(22);
        r.setUsername("root");
        r.setAuthType(AuthType.PASSWORD);
        r.setPassword("pw");
        return r;
    }
}
