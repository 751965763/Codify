package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("作业提交同步失败闭环")
class SubmissionSyncServiceTest {

    private final SubmissionService submissionService = mock(SubmissionService.class);
    private final SubmissionSyncStatusService statusService = mock(SubmissionSyncStatusService.class);
    private final WorkspaceGitService gitService = mock(WorkspaceGitService.class);
    private final GiteaService giteaService = mock(GiteaService.class);
    private final SubmissionSyncService service =
            new SubmissionSyncService(submissionService, statusService, gitService, giteaService);

    @Test
    @DisplayName("本地课程仓库推送固定原 commit，失败持久化且不继续推 Gitea")
    void localFailureMarksSubmissionFailed() throws Exception {
        Path gitBase = Path.of("git");
        doThrow(new IOException("local unavailable")).when(gitService)
                .pushToCourseRepo(Path.of("worktree"), Path.of("course.git"), "a4-u8", "abc123");
        when(gitService.courseRepoPath(gitBase, 9L)).thenReturn(Path.of("course.git"));

        service.syncAfterCommit(event());

        verify(gitService).pushToCourseRepo(Path.of("worktree"), Path.of("course.git"),
                "a4-u8", "abc123");
        verify(statusService).markFailed(eq(11L), eq("abc123"), any());
        verify(giteaService, never()).pushSubmission(any(), any(), any(), any());
    }

    @Test
    @DisplayName("权限类根因（Permission denied 包在 TransportException 内）给出可操作提示")
    void permissionDeniedRootCauseReportsStorageHint() throws Exception {
        Path gitBase = Path.of("git");
        when(gitService.courseRepoPath(gitBase, 9L)).thenReturn(Path.of("course.git"));
        // 模拟 JGit 推送链路：外层 TransportException 语义，根因是解包写 objects 被拒
        RuntimeException failure = new RuntimeException("TransportException",
                new IOException("Exception while parsing pack stream",
                        new IOException("Permission denied")));
        doThrow(failure).when(gitService)
                .pushToCourseRepo(Path.of("worktree"), Path.of("course.git"), "a4-u8", "abc123");

        service.syncAfterCommit(event());

        verify(statusService).markFailed(eq(11L), eq("abc123"),
                argThat(reason -> reason != null && reason.contains("目录不可写")
                        && reason.contains("/srv/git")));
        verify(giteaService, never()).pushSubmission(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Gitea 推送失败不再吞掉异常，提交标记为失败")
    void giteaFailureMarksSubmissionFailed() throws Exception {
        Path gitBase = Path.of("git");
        when(gitService.courseRepoPath(gitBase, 9L)).thenReturn(Path.of("course.git"));
        doThrow(new IOException("Gitea API 503")).when(giteaService)
                .pushSubmission(Path.of("worktree"), 9L, "a4-u8", "abc123");

        service.syncAfterCommit(event());

        verify(statusService).markFailed(11L, "abc123", "Gitea同步失败：Gitea API 503");
        verify(statusService, never()).markDone(any(), any());
    }

    @Test
    @DisplayName("同步成功写回 SYNCED 状态")
    void successMarksSubmissionSynced() throws Exception {
        Path gitBase = Path.of("git");
        when(gitService.courseRepoPath(gitBase, 9L)).thenReturn(Path.of("course.git"));

        service.syncAfterCommit(event());

        verify(giteaService).pushSubmission(Path.of("worktree"), 9L, "a4-u8", "abc123");
        verify(statusService).markDone(11L, "abc123");
    }

    @Test
    @DisplayName("并发重试未抢到 FAILED 状态时拒绝远程推送")
    void retryClaimPreventsConcurrentRemotePush() throws Exception {
        when(submissionService.prepareSyncRetry(11L, 8L)).thenReturn(event());
        when(statusService.claimFailedForRetry(11L, "abc123")).thenReturn(false);

        assertThatThrownBy(() -> service.retry(11L, 8L))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo(ApiCode.VALIDATION_ERROR));

        verify(gitService, never()).pushToCourseRepo(any(), any(), any(), any());
    }

    @Test
    @DisplayName("重试通过原提交事件固定 commit 并返回最新状态")
    void retryUsesOriginalCommit() throws Exception {
        Path gitBase = Path.of("git");
        when(submissionService.prepareSyncRetry(11L, 8L)).thenReturn(event());
        when(statusService.claimFailedForRetry(11L, "abc123")).thenReturn(true);
        when(gitService.courseRepoPath(gitBase, 9L)).thenReturn(Path.of("course.git"));
        SubmissionService.SubmissionRow row = mock(SubmissionService.SubmissionRow.class);
        when(submissionService.getRow(11L)).thenReturn(row);

        assertThat(service.retry(11L, 8L)).isSameAs(row);

        verify(gitService).pushToCourseRepo(Path.of("worktree"), Path.of("course.git"),
                "a4-u8", "abc123");
        verify(giteaService).pushSubmission(Path.of("worktree"), 9L, "a4-u8", "abc123");
        verify(statusService).markDone(11L, "abc123");
    }

    private SubmissionService.SubmissionPushEvent event() {
        return new SubmissionService.SubmissionPushEvent(11L, Path.of("git"), 9L,
                Path.of("worktree"), "a4-u8", "abc123");
    }
}
