package io.github.kevin.codify.web.dto.req;

import lombok.Getter;
import lombok.Setter;

/**
 * AI 配置保存请求 DTO（V7 新增）。
 *
 * <p>{@code apiKey} 传明文或空。空字符串 / null / 仅含掩码字符（如 ****）时
 * 后端不更新 {@code api_key_enc} 字段，保留原值。
 */
@Getter
@Setter
public class AiConfigSaveRequest {

    /** 大模型提供商标识 */
    private String provider;

    /** API Base URL */
    private String baseUrl;

    /** API Key（明文，空=不修改） */
    private String apiKey;

    /** 模型名称 */
    private String modelName;

    /** API请求超时秒数（10-300，默认60） */
    private Integer timeoutSeconds;
}
