package io.github.kevin.codify.web.dto;

import io.github.kevin.codify.web.dto.req.LogClearRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import tools.jackson.databind.json.JsonMapper;

/**
 * 生产链路验证：直接使用 Spring Framework 7 / Spring Boot 4.1.0 真实使用的 HTTP 消息转换器
 * {@link JacksonJsonHttpMessageConverter}（底层 {@code tools.jackson.databind.json.JsonMapper}，
 * 即 Jackson 3），喂入真实请求体字节，验证 {@code DELETE /api/operation-logs} 的 body 能被成功反序列化。
 *
 * <p>本测试不启动 Spring 上下文（沙箱无 MySQL），但复现了 MVC 收到的同一份字节与同一个转换器实现，
 * 比裸 {@code ObjectMapper.readValue} 更贴近真实链路。
 */
class LogClearRequestMessageConverterTest {

    /** 与生产 MVC 注册的转换器同类型、同底层 mapper（Jackson 3）。 */
    private final JacksonJsonHttpMessageConverter converter =
            new JacksonJsonHttpMessageConverter(JsonMapper.builder().build());

    /** 未加 @JsonFormat 的对照组：用于证明 Jackson 3 默认只认 ISO-8601 的 'T'。 */
    record ControlDto(LocalDateTime startDate) {}

    private static HttpInputMessage jsonInput(String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(bytes);
            }

            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }
        };
    }

    @Test
    @DisplayName("转换器可读 LogClearRequest/JSON（前置条件）")
    void converterCanReadLogClearRequest() {
        assertTrue(converter.canRead(LogClearRequest.class, MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("消息转换器层：报障用例 00:00:00 / 23:59:59 空格格式反序列化成功")
    void shouldDeserializeSpaceSeparatedBodyThroughConverter() throws Exception {
        String body = "{\"startDate\":\"2026-09-13 00:00:00\",\"endDate\":\"2026-09-13 23:59:59\"}";

        Object result = converter.read(LogClearRequest.class, jsonInput(body));

        assertNotNull(result);
        LogClearRequest request = (LogClearRequest) result;
        assertEquals(LocalDateTime.of(2026, 9, 13, 0, 0, 0), request.getStartDate(),
                "报障用例 00:00:00 必须通过");
        assertEquals(LocalDateTime.of(2026, 9, 13, 23, 59, 59), request.getEndDate());
    }

    @Test
    @DisplayName("消息转换器层：单数字月/日零填充串（2026-09-03）也通过")
    void shouldDeserializeZeroPaddedSingleDigit() throws Exception {
        String body = "{\"startDate\":\"2026-09-03 08:05:07\",\"endDate\":\"2026-09-03 08:05:07\"}";

        LogClearRequest request =
                (LogClearRequest) converter.read(LogClearRequest.class, jsonInput(body));

        assertEquals(LocalDateTime.of(2026, 9, 3, 8, 5, 7), request.getStartDate());
    }

    @Test
    @DisplayName("消息转换器层：@JsonFormat 生效——ISO-8601 的 'T' 串被拒绝")
    void shouldRejectIsoThroughConverter() {
        String body = "{\"startDate\":\"2026-09-13T00:00:00\",\"endDate\":\"2026-09-13T23:59:59\"}";

        assertThrows(HttpMessageNotReadableException.class,
                () -> converter.read(LogClearRequest.class, jsonInput(body)));
    }

    @Test
    @DisplayName("对照组：未加 @JsonFormat 的类型拒绝空格格式、接受 ISO——证明空格支持来自注解")
    void controlProvesAnnotationIsTheCause() throws Exception {
        // 默认 Jackson 3 只认 ISO-8601 的 'T'
        assertThrows(HttpMessageNotReadableException.class,
                () -> converter.read(ControlDto.class, jsonInput("{\"startDate\":\"2026-09-13 00:00:00\"}")));

        ControlDto ok = (ControlDto) converter.read(ControlDto.class,
                jsonInput("{\"startDate\":\"2026-09-13T00:00:00\"}"));
        assertEquals(LocalDateTime.of(2026, 9, 13, 0, 0, 0), ok.startDate());
    }
}
