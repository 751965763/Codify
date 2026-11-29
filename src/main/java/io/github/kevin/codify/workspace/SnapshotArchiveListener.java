package io.github.kevin.codify.workspace;

import io.github.kevin.codify.entity.CodeSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class SnapshotArchiveListener {

    private final SnapshotArchiveService archiveService;
    private final SnapshotArchiveStatusService archiveStatusService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void archiveCommittedSnapshot(SnapshotService.ArchiveEvent event) {
        CodeSnapshot snapshot = event.snapshot();
        try {
            SnapshotArchiveService.ArchiveResult archive =
                    archiveService.archiveWorkspace(event.workspace(), event.workTree());
            snapshot.setStorageKey(archive.storageKey());
            snapshot.setSizeBytes(archive.sizeBytes());
            snapshot.setFileCount(archive.fileCount());
            snapshot.setArchiveStatus(CodeSnapshot.ARCHIVE_DONE);
            snapshot.setArchiveFailReason(null);
            event.trimmed().addAll(archive.trimmed());
            archiveStatusService.markDone(snapshot.getId(), archive.storageKey(), archive.sizeBytes(),
                    archive.fileCount());
        } catch (Exception e) {
            snapshot.setArchiveStatus(CodeSnapshot.ARCHIVE_PENDING);
            snapshot.setArchiveFailReason(truncate(e.getMessage()));
            archiveStatusService.markPending(snapshot.getId(), snapshot.getArchiveFailReason());
            log.warn("快照归档失败（将重试）snapshot={} reason={}", snapshot.getId(), e.getMessage());
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return "unknown";
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
