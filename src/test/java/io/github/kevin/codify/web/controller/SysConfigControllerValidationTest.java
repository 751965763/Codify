package io.github.kevin.codify.web.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.GlobalExceptionHandler;
import io.github.kevin.codify.service.SysConfigService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@DisplayName("SysConfigController：请求 DTO 校验")
@ExtendWith(MockitoExtension.class)
class SysConfigControllerValidationTest {

    @Mock
    private SysConfigService sysConfigService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new SysConfigController(sysConfigService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    @DisplayName("缺失、空白或超长配置字段被拒绝且不调用 Service")
    void put_invalidBody_rejectedBeforeService(String body) throws Exception {
        mockMvc.perform(put("/api/v1/admin/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.VALIDATION_ERROR));

        verifyNoInteractions(sysConfigService);
    }

    static Stream<String> invalidBodies() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return Stream.of(
                "{}",
                "{\"key\":null,\"value\":\"x\"}",
                "{\"key\":\"   \",\"value\":\"x\"}",
                mapper.writeValueAsString(java.util.Map.of("key", "x".repeat(129))),
                mapper.writeValueAsString(java.util.Map.of("key", "share.expiry", "value", "x".repeat(8193))));
    }

    @Test
    @DisplayName("合法请求透传 key/value")
    void put_validBody_forwardsFields() throws Exception {
        mockMvc.perform(put("/api/v1/admin/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"share.expiry\",\"value\":\"24\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.SUCCESS));

        verify(sysConfigService).put("share.expiry", "24");
    }

    @Test
    @DisplayName("value 缺省时按空字符串保存，保持既有清空语义")
    void put_missingValue_forwardsEmptyString() throws Exception {
        mockMvc.perform(put("/api/v1/admin/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"share.expiry\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.SUCCESS));

        verify(sysConfigService).put("share.expiry", "");
    }
}
