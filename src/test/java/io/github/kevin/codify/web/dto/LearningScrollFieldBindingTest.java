package io.github.kevin.codify.web.dto;

import io.github.kevin.codify.web.dto.req.LearningCompleteRequest;
import io.github.kevin.codify.web.dto.req.LearningHeartbeatRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;

/**
 * 学习请求 DTO 的「新字段真实反序列化」验证（QA 独立补充）。
 *
 * <p>目标：证明运行时 HTTP 层使用的 Jackson（Spring Boot 4.1.0 → Jackson 3，
 * {@code tools.jackson.databind.json.JsonMapper}）**确实**能绑定
 * {@code scrollRequired} / {@code readToBottom}，而不是因命名策略/未知属性被静默丢弃。
 *
 * <p>本测试刻意使用**真实的消息转换器** {@link JacksonJsonHttpMessageConverter}
 * （Spring MVC 实际注册的转换器，底层即 tools.jackson JsonMapper），
 * 而非反射/直接 setter，以贴近端到端行为。
 *
 * <p>为适配 Spring Boot 4.1.0，**不使用**任何 {@code @SpringBootTest}/{@code @WebMvcTest}/
 * {@code @MockBean}（这些注解在 Boot 4.1.0 已不存在）；纯 JUnit5。
 */
@DisplayName("学习请求 DTO：scrollRequired/readToBottom 真实 Jackson 绑定")
class LearningScrollFieldBindingTest {

    /** Spring MVC 实际注册的 JSON 转换器（默认构造 = 默认 JsonMapper）。 */
    private final JacksonJsonHttpMessageConverter converter = new JacksonJsonHttpMessageConverter();

    /** 构造一个携带 application/json 头、body 为给定 JSON 的模拟 HTTP 输入消息。 */
    private static HttpInputMessage json(String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(bytes);
            }

            @Override
            public HttpHeaders getHeaders() {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                return headers;
            }
        };
    }

    private <T> T read(String json, Class<T> type) throws Exception {
        // 转换器以 Object 为泛型参数，read 返回 Object，需要按目标类型安全转型
        Object value = converter.read(type, json(json));
        return type.cast(value);
    }

    // ---------- LearningHeartbeatRequest ----------

    @Test
    @DisplayName("心跳：scrollRequired=true, readToBottom=false 被真实绑定（未被丢弃）")
    void heartbeat_fullBinding() throws Exception {
        LearningHeartbeatRequest req =
                read("{\"recordId\":1,\"deltaSec\":5,\"scrollRequired\":true,\"readToBottom\":false}",
                        LearningHeartbeatRequest.class);

        assertThat(req.getRecordId()).isEqualTo(1L);
        assertThat(req.getDeltaSec()).isEqualTo(5);
        assertThat(req.getScrollRequired()).isTrue();
        assertThat(req.getReadToBottom()).isFalse();
    }

    @Test
    @DisplayName("心跳：scrollRequired=false 绑定为 FALSE（非 null）")
    void heartbeat_explicitFalse() throws Exception {
        LearningHeartbeatRequest req =
                read("{\"recordId\":1,\"deltaSec\":5,\"scrollRequired\":false,\"readToBottom\":false}",
                        LearningHeartbeatRequest.class);

        assertThat(req.getScrollRequired()).isFalse();
        assertThat(req.getReadToBottom()).isFalse();
    }

    @Test
    @DisplayName("心跳：字段缺省 → 两字段为 null 且不抛异常（向后兼容）")
    void heartbeat_fieldsAbsent() {
        assertThatCode(() -> {
            LearningHeartbeatRequest req =
                    read("{\"recordId\":1,\"deltaSec\":5}", LearningHeartbeatRequest.class);
            assertThat(req.getScrollRequired()).isNull();
            assertThat(req.getReadToBottom()).isNull();
        }).doesNotThrowAnyException();
    }

    // ---------- LearningCompleteRequest ----------

    @Test
    @DisplayName("完成：scrollRequired=true, readToBottom=false 被真实绑定（未被丢弃）")
    void complete_fullBinding() throws Exception {
        LearningCompleteRequest req =
                read("{\"recordId\":1,\"scrollRequired\":true,\"readToBottom\":false}",
                        LearningCompleteRequest.class);

        assertThat(req.getRecordId()).isEqualTo(1L);
        assertThat(req.getScrollRequired()).isTrue();
        assertThat(req.getReadToBottom()).isFalse();
    }

    @Test
    @DisplayName("完成：scrollRequired=false 绑定为 FALSE（非 null）")
    void complete_explicitFalse() throws Exception {
        LearningCompleteRequest req =
                read("{\"recordId\":1,\"scrollRequired\":false,\"readToBottom\":false}",
                        LearningCompleteRequest.class);

        assertThat(req.getScrollRequired()).isFalse();
        assertThat(req.getReadToBottom()).isFalse();
    }

    @Test
    @DisplayName("完成：字段缺省 → 两字段为 null 且不抛异常（向后兼容）")
    void complete_fieldsAbsent() {
        assertThatCode(() -> {
            LearningCompleteRequest req =
                    read("{\"recordId\":1}", LearningCompleteRequest.class);
            assertThat(req.getScrollRequired()).isNull();
            assertThat(req.getReadToBottom()).isNull();
        }).doesNotThrowAnyException();
    }
}
