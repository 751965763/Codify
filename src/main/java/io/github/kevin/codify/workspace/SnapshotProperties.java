package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 快照策略配置（codify.snapshot.*，FR-04-01 / FR-04-06 / FR-04-07）。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.snapshot")
public class SnapshotProperties {

    /** 自动快照间隔秒（FR-04-01）。 */
    private int autoIntervalSeconds = 30;

    /** 自动快照活跃窗口（分钟）：last_active_at 在窗口内才参与扫描。 */
    private int activeWindowMinutes = 5;

    /** 保留策略（FR-04-06）：单工作区 AUTO/GUARD 快照元数据保留条数。 */
    private int autoRetainCount = 200;

    /** 归档包字节上限（FR-04-07，默认 20MB）。 */
    private long archiveMaxBytes = 20L * 1024 * 1024;

    /** 归档包文件数上限（FR-04-07，默认 500）。 */
    private int archiveMaxFiles = 500;
}
