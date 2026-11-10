package io.github.kevin.shellforge.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * V15 远程文件管理（SFTP）配置属性。
 *
 * <p>启动类未标注 {@code @ConfigurationPropertiesScan}，因此本类需显式声明
 * {@link Component} 才能被扫描注册（参考 {@link EncryptProperties}）。
 *
 * <p>安全口径：浏览（list/download）仅做路径规范化防穿越；写操作（mkdir/rename/
 * upload/delete）额外要求目标落在 {@link #writableRoots} 之下，防止越权改写系统文件。
 */
@Component
@ConfigurationProperties(prefix = "shellforge.file-manager")
public class FileManagerProperties {

    /** SSH 会话连接超时（毫秒）。 */
    private int connectTimeout = 10000;

    /** SFTP 通道连接超时（毫秒）。 */
    private int channelTimeout = 5000;

    /** 单文件上传大小上限（字节），与 spring.servlet.multipart.max-file-size=10MB 对齐。 */
    private long maxUploadSize = 10L * 1024 * 1024;

    /** 单文件下载大小上限（字节）。 */
    private long maxDownloadSize = 50L * 1024 * 1024;

    /** 递归删除允许的最大条目数，超过则拒绝删除。 */
    private int maxDeleteEntries = 1000;

    /** 递归删除允许的最大目录深度。 */
    private int maxDeleteDepth = 20;

    /** 写操作允许的根目录前缀（规范化后比较）。 */
    private List<String> writableRoots = new ArrayList<>(List.of("/home", "/tmp", "/opt/shellforge"));

    public int getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(int connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public int getChannelTimeout() {
        return channelTimeout;
    }

    public void setChannelTimeout(int channelTimeout) {
        this.channelTimeout = channelTimeout;
    }

    public long getMaxUploadSize() {
        return maxUploadSize;
    }

    public void setMaxUploadSize(long maxUploadSize) {
        this.maxUploadSize = maxUploadSize;
    }

    public long getMaxDownloadSize() {
        return maxDownloadSize;
    }

    public void setMaxDownloadSize(long maxDownloadSize) {
        this.maxDownloadSize = maxDownloadSize;
    }

    public int getMaxDeleteEntries() {
        return maxDeleteEntries;
    }

    public void setMaxDeleteEntries(int maxDeleteEntries) {
        this.maxDeleteEntries = maxDeleteEntries;
    }

    public int getMaxDeleteDepth() {
        return maxDeleteDepth;
    }

    public void setMaxDeleteDepth(int maxDeleteDepth) {
        this.maxDeleteDepth = maxDeleteDepth;
    }

    public List<String> getWritableRoots() {
        return writableRoots;
    }

    public void setWritableRoots(List<String> writableRoots) {
        this.writableRoots = writableRoots;
    }
}
