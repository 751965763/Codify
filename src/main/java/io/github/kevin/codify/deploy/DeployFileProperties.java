package io.github.kevin.codify.deploy;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 部署文件管理配置：Codify 容器内挂载的部署目录根（只读/读写由 compose 挂载决定）。
 *
 * <p>与 V15 远程 SFTP 文件管理相互独立：本模块只操作挂载进应用容器的本机部署目录，
 * 所有逻辑路径（{@code /} 为部署根）经规范化与物理包含校验，禁止越出根目录。
 */
@Component
@ConfigurationProperties(prefix = "codify.deploy")
@Getter
@Setter
public class DeployFileProperties {

    /** 部署目录在容器内的挂载根；生产由 DEPLOY_FILE_ROOT 覆盖为 /deploy。 */
    private String root = "/deploy";

    /** 单文件上传上限（字节），与 spring.servlet.multipart.max-file-size 对齐。 */
    private long maxUploadSize = 10L * 1024 * 1024;

    /** 单文件下载上限（字节）。 */
    private long maxDownloadSize = 50L * 1024 * 1024;

    /** 递归删除允许的最大条目数。 */
    private int maxDeleteEntries = 1000;

    /** 递归删除允许的最大目录深度。 */
    private int maxDeleteDepth = 20;
}
