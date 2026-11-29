package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.Workspace;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("快照归档提交后事件")
class SnapshotArchiveListenerTest {

    private final SnapshotArchiveService archiveService = mock(SnapshotArchiveService.class);
    private final SnapshotArchiveStatusService statusService = mock(SnapshotArchiveStatusService.class);
    private final SnapshotArchiveListener listener =
            new SnapshotArchiveListener(archiveService, statusService);

    @Test
    @DisplayName("归档成功后更新快照与独立归档状态")
    void archiveSuccessUpdatesSnapshotAndStatus() throws IOException {
        CodeSnapshot snapshot = snapshot();
        Workspace workspace = new Workspace();
        workspace.setId(7L);
        List<String> trimmed = new ArrayList<>();
        SnapshotArchiveService.ArchiveResult result =
                new SnapshotArchiveService.ArchiveResult("namespace/snap.zip", 2048L, 3,
                        List.of("dist 已裁剪"));
        when(archiveService.archiveWorkspace(workspace, Path.of("worktree")))
                .thenReturn(result);

        listener.archiveCommittedSnapshot(
                new SnapshotService.ArchiveEvent(snapshot, workspace, Path.of("worktree"), trimmed));

        assertThat(snapshot.getStorageKey()).isEqualTo("namespace/snap.zip");
        assertThat(snapshot.getSizeBytes()).isEqualTo(2048L);
        assertThat(snapshot.getFileCount()).isEqualTo(3);
        assertThat(snapshot.getArchiveStatus()).isEqualTo(CodeSnapshot.ARCHIVE_DONE);
        assertThat(trimmed).containsExactly("dist 已裁剪");
        verify(statusService).markDone(1L, "namespace/snap.zip", 2048L, 3);
    }

    @Test
    @DisplayName("归档失败保留待重试状态且不影响已提交练习")
    void archiveFailureKeepsPendingStatus() throws IOException {
        CodeSnapshot snapshot = snapshot();
        Workspace workspace = new Workspace();
        List<String> trimmed = new ArrayList<>();
        doThrow(new IOException("storage unavailable"))
                .when(archiveService).archiveWorkspace(any(), any());

        listener.archiveCommittedSnapshot(
                new SnapshotService.ArchiveEvent(snapshot, workspace, Path.of("worktree"), trimmed));

        assertThat(snapshot.getArchiveStatus()).isEqualTo(CodeSnapshot.ARCHIVE_PENDING);
        assertThat(snapshot.getArchiveFailReason()).isEqualTo("storage unavailable");
        verify(statusService).markPending(1L, "storage unavailable");
    }

    private CodeSnapshot snapshot() {
        CodeSnapshot snapshot = new CodeSnapshot();
        snapshot.setId(1L);
        snapshot.setArchiveStatus(CodeSnapshot.ARCHIVE_PENDING);
        return snapshot;
    }
}
