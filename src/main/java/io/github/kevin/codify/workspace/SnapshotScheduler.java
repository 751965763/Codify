package io.github.kevin.codify.workspace;

import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 自动快照调度（FR-04-01：服务端每 30 秒生成一次增量快照）+ 归档重试（NFR-03）。
 *
 * <p>扫描规则：last_active_at 在活跃窗口内的工作区 → JGit status 有未提交变更 →
 * AUTO 快照（git commit 承载，仅变更文件入库，元数据落 MySQL）。
 * 单线程顺序执行，避免同一工作区并发提交。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(SnapshotProperties.class)
public class SnapshotScheduler {

    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceService workspaceService;
    private final SnapshotService snapshotService;
    private final WorkspaceGitService workspaceGitService;
    private final SnapshotProperties snapshotProperties;

    /** 自动快照：fixedDelay 保证上一轮结束后再计时。 */
    @Scheduled(fixedDelayString = "#{@snapshotProperties.autoIntervalSeconds * 1000}")
    public void autoSnapshot() {
        LocalDateTime window = LocalDateTime.now()
                .minusMinutes(snapshotProperties.getActiveWindowMinutes());
        List<Workspace> active = workspaceMapper.selectActive(window, 50);
        for (Workspace ws : active) {
            try {
                Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
                if (!Files.isDirectory(workTree)) {
                    continue;
                }
                if (!workspaceGitService.hasUncommittedChanges(workTree)) {
                    continue;
                }
                SnapshotService.CreateResult result = snapshotService.create(
                        ws, CodeSnapshot.TYPE_AUTO, null);
                log.debug("自动快照 workspace={} commit={} changed={}", ws.getNamespace(),
                        result.snapshot().gitCommit().substring(0, 8),
                        result.snapshot().fileCount());
            } catch (Exception e) {
                log.warn("自动快照失败 workspace={} reason={}", ws.getNamespace(), e.getMessage());
            }
        }
    }

    /** 归档重试队列（NFR-03）：每分钟重试 PENDING 的 MANUAL/SUBMIT 归档。 */
    @Scheduled(fixedDelay = 60_000)
    public void retryArchives() {
        try {
            int done = snapshotService.retryPendingArchives();
            if (done > 0) {
                log.info("归档重试完成 {} 条", done);
            }
        } catch (Exception e) {
            log.warn("归档重试任务异常：{}", e.getMessage());
        }
    }
}
