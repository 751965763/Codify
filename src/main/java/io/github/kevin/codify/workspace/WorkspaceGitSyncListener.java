package io.github.kevin.codify.workspace;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class WorkspaceGitSyncListener {

    private final GiteaService giteaService;
    private final WorkspaceGitService gitService;
    private final SubmissionSyncService submissionSyncService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void pushManualSnapshot(SnapshotFacadeServiceImpl.ManualSnapshotPushEvent event) {
        try {
            giteaService.pushManualSnapshot(event.workTree(), event.workspace(), event.gitCommit());
        } catch (Exception e) {
            log.warn("手动快照推送失败 workspaceId={} commit={}: {}",
                    event.workspace().getId(), event.gitCommit(), e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void pushSubmission(SubmissionService.SubmissionPushEvent event) {
        try {
            submissionSyncService.syncAfterCommit(event);
        } catch (Exception e) {
            // 状态写回失败也不能影响已成功提交的 API；同步服务会保留可诊断日志。
            log.error("作业提交同步状态写回失败 submissionId={} commit={}",
                    event.submissionId(), event.gitCommit(), e);
        }
    }
}
