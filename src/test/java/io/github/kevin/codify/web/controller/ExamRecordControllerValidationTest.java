package io.github.kevin.codify.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.GlobalExceptionHandler;
import io.github.kevin.codify.service.ExamRecordService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.executable.ExecutableValidator;
import java.lang.reflect.Method;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@DisplayName("练习记录控制器参数校验与响应契约")
@ExtendWith(MockitoExtension.class)
class ExamRecordControllerValidationTest {

    @Mock
    private ExamRecordService examRecordService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ExamRecordController(examRecordService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("开始代码练习缺少课程时拒绝进入服务")
    void codeStartRequiresCourse() throws Exception {
        mockMvc.perform(post("/api/exam-records/code-start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.VALIDATION_ERROR));

        verifyNoInteractions(examRecordService);
    }

    @Test
    @DisplayName("提交代码说明超过长度时拒绝进入服务")
    void submitCodeRejectsLongLabel() throws Exception {
        mockMvc.perform(post("/api/exam-records/5/submit-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"" + "x".repeat(129) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.VALIDATION_ERROR));

        verifyNoInteractions(examRecordService);
    }

    @Test
    @DisplayName("分页大小超过一百时拒绝进入服务")
    void pageRejectsSizeAboveLimit() throws Exception {
        ExamRecordController controller = new ExamRecordController(examRecordService);
        Method method = ExamRecordController.class.getDeclaredMethod("page", long.class, long.class);
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            ExecutableValidator validator = factory.getValidator().forExecutables();
            Set<ConstraintViolation<ExamRecordController>> violations = validator.validateParameters(
                    controller, method, new Object[]{1L, 101L});
            assertThat(violations).anyMatch(violation ->
                    violation.getPropertyPath().toString().endsWith("size"));
        }
        verifyNoInteractions(examRecordService);
    }

    @Test
    @DisplayName("终端记录读取保持 transcript DTO 形状且缺失时返回空串")
    void transcriptUsesDtoAndDefaultsToEmpty() throws Exception {
        when(examRecordService.getTranscript(5L)).thenReturn(null);

        mockMvc.perform(get("/api/exam-records/5/transcript"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiCode.SUCCESS))
                .andExpect(jsonPath("$.data.transcript").value(""));

        verify(examRecordService).getTranscript(5L);
    }
}
