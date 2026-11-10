package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * AI 配置实体（V7 新增），对应数据库表 {@code sys_ai_config}。
 *
 * <p>单行配置表，系统全局仅一组配置。应用层通过 id=1 的 UPSERT 保证单行。
 * {@code apiKeyEnc} 使用 AES-256-GCM 加密存储，与 {@code host.password_enc} 方案一致。
 */
@Getter
@Setter
@TableName("sys_ai_config")
public class SysAiConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 大模型提供商标识（openai/hunyuan/ollama/custom） */
    @TableField("provider")
    private String provider;

    /** API Base URL */
    @TableField("base_url")
    private String baseUrl;

    /** API Key（AES-256-GCM 加密存储） */
    @TableField("api_key_enc")
    private String apiKeyEnc;

    /** 模型名称（如 gpt-4o/hunyuan-pro/llama3:8b） */
    @TableField("model_name")
    private String modelName;

    @TableField("created_at")
    private LocalDateTime createdAt;

    /** API请求超时秒数（10-300，默认60） */
    @TableField("timeout_seconds")
    private Integer timeoutSeconds;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
