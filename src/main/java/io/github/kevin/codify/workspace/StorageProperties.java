package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 快照归档对象存储配置（codify.storage.minio.*，Sprint 3 FR-04-03）。
 *
 * <p>存储策略：优先 MinIO（S3 兼容，便于未来上云）；MinIO 不可达时自动回退
 * 本地文件系统目录（NFR-11 存储与业务解耦），storageKey 以 {@code file://} 前缀区分。
 * 由 MinioConfig 的 @EnableConfigurationProperties 注册为唯一 Bean（勿加 @Component）。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "codify.storage.minio")
public class StorageProperties {

    private String endpoint = "http://localhost:9000";

    private String accessKey;

    private String secretKey;

    private String bucket = "codify-snapshots";

    /** 文件回退目录（MinIO 不可用时归档落盘；容器内 /srv/archives）。 */
    private String fallbackDir = "./data/archives";
}
