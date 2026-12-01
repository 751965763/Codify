package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;

import io.minio.MinioClient;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

class MinioConfigTest {

    @Test
    void doesNotCreateClientWhenCredentialsAreMissing() {
        try (var context = context(Map.of(
                "codify.storage.minio.access-key", "",
                "codify.storage.minio.secret-key", ""))) {
            assertThat(context.getBeansOfType(MinioClient.class)).isEmpty();
        }
    }

    @Test
    void createsClientWhenCredentialsAreConfigured() {
        try (var context = context(Map.of(
                "codify.storage.minio.endpoint", "http://127.0.0.1:1",
                "codify.storage.minio.access-key", "access",
                "codify.storage.minio.secret-key", "secret"))) {
            assertThat(context.getBeansOfType(MinioClient.class)).hasSize(1);
        }
    }

    private AnnotationConfigApplicationContext context(Map<String, Object> properties) {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", properties));
        context.register(MinioConfig.class);
        context.refresh();
        return context;
    }
}
