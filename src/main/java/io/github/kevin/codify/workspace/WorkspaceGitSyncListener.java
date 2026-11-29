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
            gitService.ensureCourseBareRepo(event.gitBase(), event.courseId());
            gitService.pushToCourseRepo(event.workTree(),
                    gitService.courseRepoPath(event.gitBase(), event.courseId()), event.branch());
            giteaService.pushSubmission(event.workTree(), event.courseId(),
                    event.branch(), event.gitCommit());
        } catch (Exception e) {
            log.warn("作业提交推送失败 courseId={} branch={} commit={}: {}",
                    event.courseId(), event.branch(), event.gitCommit(), e.getMessage());
        }
    }
}
