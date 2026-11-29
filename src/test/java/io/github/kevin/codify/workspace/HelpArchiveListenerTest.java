package io.github.kevin.codify.workspace;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("求助归档提交后事件")
class HelpArchiveListenerTest {

    private final SnapshotArchiveService archiveService = mock(SnapshotArchiveService.class);
    private final HelpRequestService helpRequestService = mock(HelpRequestService.class);
    private final HelpArchiveListener listener = new HelpArchiveListener(archiveService, helpRequestService);

    @Test
    @DisplayName("归档与截图成功后写入实际存储键")
    void storesArchiveAndCaptureAfterCommit() throws IOException {
        byte[] capture = new byte[] {1, 2};
        when(archiveService.store("help/7.zip", new byte[] {3})).thenReturn("objects/help-7.zip");
        when(archiveService.store("help/7-capture.png", capture)).thenReturn("objects/help-7.png");

        listener.archiveCommittedHelpRequest(new HelpRequestService.HelpArchiveEvent(
                7L, "help/7.zip", new byte[] {3}, capture));

        verify(helpRequestService).markArchiveDone(7L, "objects/help-7.zip", "objects/help-7.png");
        verify(helpRequestService, never()).markArchiveFailed(any());
    }

    @Test
    @DisplayName("主归档失败时标记失败且不写完成状态")
    void marksFailureWhenArchiveStoreFails() throws IOException {
        doThrow(new IOException("storage unavailable"))
                .when(archiveService).store(eq("help/7.zip"), any());

        listener.archiveCommittedHelpRequest(new HelpRequestService.HelpArchiveEvent(
                7L, "help/7.zip", new byte[] {3}, null));

        verify(helpRequestService).markArchiveFailed(7L);
        verify(helpRequestService, never()).markArchiveDone(any(), any(), any());
    }

    @Test
    @DisplayName("截图失败不阻断求助主归档")
    void captureFailureStillCompletesArchive() throws IOException {
        when(archiveService.store("help/7.zip", new byte[] {3})).thenReturn("objects/help-7.zip");
        doThrow(new IOException("capture unavailable"))
                .when(archiveService).store(eq("help/7-capture.png"), any());

        listener.archiveCommittedHelpRequest(new HelpRequestService.HelpArchiveEvent(
                7L, "help/7.zip", new byte[] {3}, new byte[] {1}));

        verify(helpRequestService).markArchiveDone(7L, "objects/help-7.zip", null);
        verify(helpRequestService, never()).markArchiveFailed(any());
    }
}
