package io.github.kevin.codify.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GlobalExceptionHandlerTest {

    @Test
    @DisplayName("未预期异常只返回统一提示，不泄漏内部信息")
    void handleOtherDoesNotEchoExceptionMessage() {
        R<Void> response = new GlobalExceptionHandler().handleOther(
                new IllegalStateException("SELECT * FROM secret_table at /app/config"));

        assertThat(response.getCode()).isEqualTo(ApiCode.INTERNAL);
        assertThat(response.getMessage()).isEqualTo("系统繁忙，请稍后再试");
        assertThat(response.getMessage()).doesNotContain("SELECT", "secret", "/app");
    }
}
