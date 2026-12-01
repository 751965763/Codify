package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.service.MessageService;
import io.github.kevin.codify.service.RefreshTokenService;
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

    @Scheduled(fixedDelayString = "${codify.retention.cleanup-interval-ms:3600000}",
            initialDelayString = "${codify.retention.initial-delay-ms:60000}")
    public void cleanup() {
        try {
            int tokens = refreshTokenService.deleteExpired(500);
            int messages = messageService.deleteReadMessagesOlderThan(
                    LocalDateTime.now().minusDays(90), 500);
            if (tokens + messages > 0) {
                log.info("保留策略清理 tokens={} messages={}", tokens, messages);
            }
        } catch (RuntimeException e) {
            log.error("保留策略清理失败", e);
        }
    }
}
