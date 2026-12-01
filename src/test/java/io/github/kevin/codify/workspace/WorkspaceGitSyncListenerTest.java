package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.kevin.codify.entity.Workspace;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Git 同步提交后事件")
class WorkspaceGitSyncListenerTest {

    private final GiteaService giteaService = mock(GiteaService.class);
    private final WorkspaceGitService gitService = mock(WorkspaceGitService.class);
    private final SubmissionSyncService submissionSyncService = mock(SubmissionSyncService.class);
    private final WorkspaceGitSyncListener listener =
            new WorkspaceGitSyncListener(giteaService, gitService, submissionSyncService);

    @Test
    @DisplayName("手动快照在提交后推送")
    void pushesManualSnapshot() throws Exception {
        Workspace workspace = new Workspace();
        workspace.setId(7L);
        Path workTree = Path.of("worktree");

        listener.pushManualSnapshot(new SnapshotFacadeServiceImpl.ManualSnapshotPushEvent(
                workspace, workTree, "abc123"));

        verify(giteaService).pushManualSnapshot(workTree, workspace, "abc123");
    }

    @Test
    @DisplayName("作业提交在提交后交给同步服务并携带提交 ID")
    void pushesSubmissionAfterCommit() {
        Path gitBase = Path.of("git");
        Path workTree = Path.of("worktree");
        SubmissionService.SubmissionPushEvent event = new SubmissionService.SubmissionPushEvent(
                11L, gitBase, 9L, workTree, "a4-u8", "abc123");

        listener.pushSubmission(event);

        verify(submissionSyncService).syncAfterCommit(event);
    }

    @Test
    @DisplayName("提交后同步失败不向已提交事务抛出异常")
    void syncFailureDoesNotFailCommittedRequest() throws Exception {
        doThrow(new IllegalStateException("gitea unavailable")).when(giteaService)
                .pushManualSnapshot(any(), any(), any());

        assertThatCode(() -> listener.pushManualSnapshot(
                new SnapshotFacadeServiceImpl.ManualSnapshotPushEvent(
                        new Workspace(), Path.of("worktree"), "abc123"))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("状态写回异常不影响已成功提交的 API")
    void statusFailureDoesNotFailCommittedRequest() {
        SubmissionService.SubmissionPushEvent event = new SubmissionService.SubmissionPushEvent(
                11L, Path.of("git"), 9L, Path.of("worktree"), "a4-u8", "abc123");
        doThrow(new IllegalStateException("database unavailable"))
                .when(submissionSyncService).syncAfterCommit(event);

        assertThatCode(() -> listener.pushSubmission(event)).doesNotThrowAnyException();
    }
}
