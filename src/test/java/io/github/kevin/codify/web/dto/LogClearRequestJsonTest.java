package io.github.kevin.codify.web.dto;

import io.github.kevin.codify.web.dto.req.LogClearRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link LogClearRequest} JSON 反序列化测试。
 *
 * <p>验证 {@code @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")} 使空格分隔的时间串
 * （前端 {@code fmt()} 与 {@code SysOperationLogServiceImpl.DTF} 使用的格式）能够被正确反序列化，
 * 同时证明该注解确实改写了 Jackson 的期望格式（不再接受默认 ISO-8601 串）。
 *
 * <p>本测试仅使用纯 JUnit5，不依赖任何 Spring 测试上下文。
 *
 * <p>注意：Spring Boot 4.1.0 的 HTTP 层使用 Jackson 3（{@code tools.jackson.*}），
 * 其 java.time 支持（{@code tools.jackson.databind.ext.javatime}）已内置于 databind 核心，
 * 无需再注册 {@code JavaTimeModule}（{@code jackson-datatype-jsr310} 亦不在类路径上）。
 * 因此这里直接用 {@link JsonMapper} 复现真实运行环境的反序列化行为。
 */
class LogClearRequestJsonTest {

    /** 与 Spring Boot 4.1.0 MVC 引擎一致：JsonMapper，内建 java.time 支持。 */
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    @DisplayName("空格分隔的时间串可成功反序列化")
    void shouldDeserializeSpaceSeparatedDateTime() {
        String json = "{\"startDate\":\"2026-09-13 00:00:00\",\"endDate\":\"2026-09-13 23:59:59\"}";

        LogClearRequest request = jsonMapper.readValue(json, LogClearRequest.class);

        assertNotNull(request);
        assertEquals(LocalDateTime.of(2026, 9, 13, 0, 0, 0), request.getStartDate());
        assertEquals(LocalDateTime.of(2026, 9, 13, 23, 59, 59), request.getEndDate());
    }

    @Test
    @DisplayName("ISO-8601 串现在会被拒绝，证明注解确实改写了期望格式")
    void shouldRejectIsoDateTimeAfterFormatOverride() {
        String json = "{\"startDate\":\"2026-09-13T00:00:00\",\"endDate\":\"2026-09-13T23:59:59\"}";

        assertThrows(InvalidFormatException.class,
                () -> jsonMapper.readValue(json, LogClearRequest.class));
    }
}
