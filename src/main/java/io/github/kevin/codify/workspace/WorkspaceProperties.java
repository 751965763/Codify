package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 工作区配置（codify.workspace.*，NFR-06 资源配额）。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.workspace")
public class WorkspaceProperties {

    /** 工作区根目录（容器内 /srv/workspaces，本地 dev 默认 ./data/workspaces）。 */
    private String baseDir = "./data/workspaces";

    /** 每工作区目录配额（字节），默认 2GB（NFR-06）。 */
    private long quotaBytes = 2L * 1024 * 1024 * 1024;

    /** 单文件大小上限（字节），默认 5MB（NFR-06）。 */
    private long maxFileBytes = 5L * 1024 * 1024;
}
