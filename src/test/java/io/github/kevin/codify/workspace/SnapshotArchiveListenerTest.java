package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

@DisplayName("快照归档提交后事件")
class SnapshotArchiveListenerTest {

    private final SnapshotArchiveService archiveService = mock(SnapshotArchiveService.class);
    private final SnapshotArchiveStatusService statusService = mock(SnapshotArchiveStatusService.class);

    @Test
    @DisplayName("初次归档固定事件 commit 并更新快照与独立归档状态")
    void archiveSuccessUsesEventCommitAndUpdatesStatus() throws IOException, GitAPIException {
        SnapshotService snapshotService = mock(SnapshotService.class);
        CodeSnapshot snapshot = snapshot();
        Workspace workspace = workspace();
        List<String> trimmed = new ArrayList<>();
        when(snapshotService.archiveCommit(workspace, "abc123")).thenReturn(new byte[]{1, 2, 3});
        when(archiveService.upload("c1-u1/snap-1.zip", new byte[]{1, 2, 3})).thenReturn("stored.zip");

        new SnapshotArchiveListener(snapshotService, archiveService, statusService)
                .archiveCommittedSnapshot(new SnapshotService.ArchiveEvent(
                        snapshot, workspace, "abc123", trimmed));

        assertThat(snapshot.getStorageKey()).isEqualTo("stored.zip");
        assertThat(snapshot.getSizeBytes()).isEqualTo(3L);
        assertThat(snapshot.getFileCount()).isEqualTo(1);
        assertThat(snapshot.getArchiveStatus()).isEqualTo(CodeSnapshot.ARCHIVE_DONE);
        verify(snapshotService).archiveCommit(workspace, "abc123");
        verify(statusService).markDone(1L, "stored.zip", 3L, 1);
    }

    @Test
    @DisplayName("归档失败保留待重试状态且不影响已提交练习")
    void archiveFailureKeepsPendingStatus() throws IOException, GitAPIException {
        SnapshotService snapshotService = mock(SnapshotService.class);
        CodeSnapshot snapshot = snapshot();
        Workspace workspace = workspace();
        List<String> trimmed = new ArrayList<>();
        doThrow(new IOException("storage unavailable"))
                .when(snapshotService).archiveCommit(workspace, "abc123");

        new SnapshotArchiveListener(snapshotService, archiveService, statusService)
                .archiveCommittedSnapshot(new SnapshotService.ArchiveEvent(
                        snapshot, workspace, "abc123", trimmed));

        assertThat(snapshot.getArchiveStatus()).isEqualTo(CodeSnapshot.ARCHIVE_PENDING);
        assertThat(snapshot.getArchiveFailReason()).isEqualTo("storage unavailable");
        verify(statusService).markPending(1L, "storage unavailable");
    }

    @Test
    @DisplayName("工作区后续修改与 HEAD 前进不改变初次归档内容")
    @SuppressWarnings("unchecked")
    void archiveContainsFrozenCommitAfterWorkspaceChanges(@TempDir Path tempDir) throws Exception {
        WorkspaceService workspaceService = mock(WorkspaceService.class);
        when(workspaceService.workspaceRoot()).thenReturn(tempDir);
        SnapshotService snapshotService = new SnapshotService(workspaceService,
                new WorkspaceGitService(), archiveService, mock(CodeSnapshotMapper.class),
                new SnapshotProperties(), statusService, mock(ApplicationEventPublisher.class));
        Path workTree = tempDir.resolve("c1-u1");
        Files.createDirectories(workTree);
        String frozenCommit;
        try (Git git = Git.init().setDirectory(workTree.toFile()).call()) {
            Files.writeString(workTree.resolve("index.html"), "frozen");
            git.add().addFilepattern(".").call();
            frozenCommit = git.commit().setMessage("frozen").setAuthor("test", "test@example.com")
                    .setCommitter("test", "test@example.com").call().getName();
            Files.writeString(workTree.resolve("index.html"), "changed later");
            git.add().addFilepattern(".").call();
            git.commit().setMessage("later").setAuthor("test", "test@example.com")
                    .setCommitter("test", "test@example.com").call();
        }
        when(archiveService.upload(any(), any())).thenReturn("stored.zip");
        CodeSnapshot snapshot = snapshot();

        new SnapshotArchiveListener(snapshotService, archiveService, statusService)
                .archiveCommittedSnapshot(new SnapshotService.ArchiveEvent(
                        snapshot, workspace(), frozenCommit, new ArrayList<>()));

        ArgumentCaptor<byte[]> archive = ArgumentCaptor.forClass(byte[].class);
        verify(archiveService).upload(any(), archive.capture());
        try (ZipInputStream zip = new ZipInputStream(
                new java.io.ByteArrayInputStream(archive.getValue()))) {
            assertThat(zip.getNextEntry().getName()).isEqualTo("index.html");
            assertThat(new String(zip.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("frozen");
        }
    }

    private CodeSnapshot snapshot() {
        CodeSnapshot snapshot = new CodeSnapshot();
        snapshot.setId(1L);
        snapshot.setFileCount(1);
        snapshot.setArchiveStatus(CodeSnapshot.ARCHIVE_PENDING);
        return snapshot;
    }

    private Workspace workspace() {
        Workspace workspace = new Workspace();
        workspace.setId(7L);
        workspace.setNamespace("c1-u1");
        return workspace;
    }
}
