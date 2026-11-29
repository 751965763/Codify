package io.github.kevin.codify.workspace;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class HelpArchiveListener {

    private final SnapshotArchiveService archiveService;
    private final HelpRequestService helpRequestService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void archiveCommittedHelpRequest(HelpRequestService.HelpArchiveEvent event) {
        try {
            String archiveKey = archiveService.store(event.archiveKey(), event.archiveBytes());
            String captureKey = null;
            if (event.captureBytes() != null) {
                try {
                    captureKey = archiveService.store(
                            "help/" + event.helpRequestId() + "-capture.png", event.captureBytes());
                } catch (Exception e) {
                    log.warn("求助页面截图归档失败 helpRequestId={}: {}",
                            event.helpRequestId(), e.getMessage());
                }
            }
            helpRequestService.markArchiveDone(event.helpRequestId(), archiveKey, captureKey);
        } catch (Exception e) {
            helpRequestService.markArchiveFailed(event.helpRequestId());
            log.warn("求助归档失败 helpRequestId={}: {}", event.helpRequestId(), e.getMessage());
        }
    }
}
