package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.entity.Workspace;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Git 同步提交后事件")
class WorkspaceGitSyncListenerTest {

    private final GiteaService giteaService = mock(GiteaService.class);
    private final WorkspaceGitService gitService = mock(WorkspaceGitService.class);
    private final WorkspaceGitSyncListener listener = new WorkspaceGitSyncListener(giteaService, gitService);

    @Test
    @DisplayName("手动快照在提交后推送")
    void pushesManualSnapshot() {
        Workspace workspace = new Workspace();
        workspace.setId(7L);
        Path workTree = Path.of("worktree");

        listener.pushManualSnapshot(new SnapshotFacadeServiceImpl.ManualSnapshotPushEvent(
                workspace, workTree, "abc123"));

        verify(giteaService).pushManualSnapshot(workTree, workspace, "abc123");
    }

    @Test
    @DisplayName("作业提交先建立课程仓库再推送本地与 Gitea")
    void pushesSubmissionAfterCommit() throws Exception {
        Path gitBase = Path.of("git");
        Path workTree = Path.of("worktree");
        Path courseRepo = Path.of("course.git");
        when(gitService.courseRepoPath(gitBase, 9L)).thenReturn(courseRepo);

        listener.pushSubmission(new SubmissionService.SubmissionPushEvent(
                gitBase, 9L, workTree, "a4-u8", "abc123"));

        verify(gitService).ensureCourseBareRepo(gitBase, 9L);
        verify(gitService).pushToCourseRepo(workTree, courseRepo, "a4-u8");
        verify(giteaService).pushSubmission(workTree, 9L, "a4-u8", "abc123");
    }

    @Test
    @DisplayName("提交后同步失败不向已提交事务抛出异常")
    void syncFailureDoesNotFailCommittedRequest() {
        doThrow(new IllegalStateException("gitea unavailable")).when(giteaService)
                .pushManualSnapshot(any(), any(), any());

        assertThatCode(() -> listener.pushManualSnapshot(
                new SnapshotFacadeServiceImpl.ManualSnapshotPushEvent(
                        new Workspace(), Path.of("worktree"), "abc123"))).doesNotThrowAnyException();
    }
}
