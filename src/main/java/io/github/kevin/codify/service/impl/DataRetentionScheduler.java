package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.service.MessageService;
import io.github.kevin.codify.service.RefreshTokenService;
import io.github.kevin.codify.workspace.SubmissionAttachmentService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataRetentionScheduler {

    private final RefreshTokenService refreshTokenService;
    private final MessageService messageService;
    private final SubmissionAttachmentService attachmentService;

    @Scheduled(fixedDelayString = "${codify.retention.cleanup-interval-ms:3600000}",
            initialDelayString = "${codify.retention.initial-delay-ms:60000}")
    public void cleanup() {
        try {
            int tokens = refreshTokenService.deleteExpired(500);
            int messages = messageService.deleteReadMessagesOlderThan(
                    LocalDateTime.now().minusDays(90), 500);
            // V1.3：清理上传后 24 小时仍未随提交绑定的临时附件，避免磁盘垃圾
            int attachments = attachmentService.purgeOrphaned(
                    LocalDateTime.now().minusHours(24), 200);
            if (tokens + messages + attachments > 0) {
                log.info("保留策略清理 tokens={} messages={} attachments={}",
                        tokens, messages, attachments);
            }
        } catch (RuntimeException e) {
            log.error("保留策略清理失败", e);
        }
    }
}
