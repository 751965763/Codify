package io.github.kevin.shellforge.web.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * AI 配置返回 VO（V7 新增）。
 *
 * <p>{@code apiKeyMasked} 为脱敏后的 API Key，如 "sk-****xxxx"。
 * 前端回显时使用此字段，不暴露完整明文。
 */
@Getter
@Setter
public class AiConfigVO {

    /** 配置ID */
    private Long id;

    /** 大模型提供商标识 */
    private String provider;

    /** API Base URL */
    private String baseUrl;

    /** API Key（脱敏回显，如 "sk-****xxxx"） */
    private String apiKeyMasked;

    /** 模型名称 */
    private String modelName;

    /** API请求超时秒数（10-300，默认60） */
    private Integer timeoutSeconds;
}
