package io.github.kevin.codify.workspace;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MinIO 客户端装配（Sprint 3）。启动即校验连通性并自动建桶；
 * MinIO 暂不可用不阻断启动 —— 归档走 PENDING 重试队列（NFR-03）。
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class MinioConfig {

    @Bean
    @ConditionalOnExpression("'${codify.storage.minio.access-key:}'.trim().length() > 0 "
            + "&& '${codify.storage.minio.secret-key:}'.trim().length() > 0")
    public MinioClient minioClient(StorageProperties props) {
        MinioClient client = MinioClient.builder()
                .endpoint(props.getEndpoint())
                .credentials(props.getAccessKey(), props.getSecretKey())
                .build();
        try {
            boolean exists = client.bucketExists(
                    BucketExistsArgs.builder().bucket(props.getBucket()).build());
            if (!exists) {
                client.makeBucket(MakeBucketArgs.builder().bucket(props.getBucket()).build());
                log.info("已创建快照归档桶: {} @ {}", props.getBucket(), props.getEndpoint());
            } else {
                log.info("快照归档桶可用: {} @ {}", props.getBucket(), props.getEndpoint());
            }
        } catch (Exception e) {
            log.warn("MinIO 暂不可达（{}），归档将进入重试队列：{}", props.getEndpoint(), e.getMessage());
        }
        return client;
    }
}
