package io.github.kevin.codify.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kevin.codify.workspace.GiteaProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("部署配置回归")
class ConfigurationSecretsTest {

    @Test
    @DisplayName("应用配置与 Compose 不再包含已移除的固定密钥和密码")
    void removedDefaultSecretsStayRemoved() throws IOException {
        String configuration = Files.readString(Path.of("src/main/resources/application.yml"),
                StandardCharsets.UTF_8)
                + Files.readString(Path.of("src/main/resources/application-dev.yml"),
                        StandardCharsets.UTF_8)
                + Files.readString(Path.of("compose.yaml"), StandardCharsets.UTF_8)
                + Files.readString(Path.of("deploy/docker-compose.yml"), StandardCharsets.UTF_8)
                + Files.readString(Path.of("docs/DESIGN-org-docker.md"), StandardCharsets.UTF_8);

        assertThat(configuration).doesNotContain(
                "pleaseReplaceWithAStrongSecretAtLeast32Chars!!",
                "GITPadhjsotJDYZHA21h2Bz11Y9DMcJYNybwkGJAJhI=",
                "codify-sandbox-dev-token",
                "codify-ide-dev-secret-change-me-at-least-32-chars",
                "minioadmin123",
                "codify-preview-fallback",
                "${CODIFY_DB_PASSWORD:codify123}");
    }

    @Test
    @DisplayName("两套 Compose 默认托管 Gitea 且内部 API 指向该服务")
    void composeManagesGiteaWithConsistentInternalApi() throws IOException {
        for (String composePath : new String[] {"compose.yaml", "deploy/docker-compose.yml"}) {
            String compose = Files.readString(Path.of(composePath), StandardCharsets.UTF_8);

            assertThat(compose).contains(
                    "image: docker.gitea.com/gitea:28.4.0",
                    "container_name: codify-gitea",
                    "CODIFY_GITEA_API_URL: \"http://gitea:3000/api/v1\"",
                    "CODIFY_GITEA_WEB_URL:",
                    "GITEA__database__DB_TYPE: sqlite3",
                    "GITEA__database__PATH: /data/gitea/gitea.db",
                    "GITEA__server__ROOT_URL:",
                    "GITEA__service__DISABLE_REGISTRATION: \"true\"",
                    "codify-gitea-data:/data")
                    .doesNotContain(
                            "profiles: [gitea]",
                            "\"3000:3000\"",
                            "\"2222:22\"");
        }
    }

    @Test
    @DisplayName("Gitea 子路径代理与后端默认地址保持一致")
    void giteaSubpathAndDefaultsStayAligned() throws IOException {
        String nginx = Files.readString(Path.of("deploy/nginx/nginx.conf"), StandardCharsets.UTF_8);
        GiteaProperties properties = new GiteaProperties();

        assertThat(nginx).contains(
                "location = /gitea",
                "location ^~ /gitea/",
                "set $gitea_upstream gitea:3000;",
                "rewrite ^/gitea/(.*)$ /$1 break;",
                "proxy_pass http://$gitea_upstream;")
                .doesNotContain("proxy_pass http://gitea:3000;");
        assertThat(properties.getApiUrl()).isEqualTo("http://gitea:3000/api/v1");
        assertThat(properties.getWebUrl()).endsWith(":8090/gitea");
    }
}
