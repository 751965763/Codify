package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.mapper.ExamSessionMapper;
import io.github.kevin.codify.service.ExamSessionService;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExamExpiryScheduler {

    private final ExamSessionMapper examSessionMapper;
    private final ExamSessionService examSessionService;

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void submitExpiredSessions() {
        List<Long> sessionIds = examSessionMapper.selectExpiredIds(
                "ENTERED", LocalDateTime.now(), 200);
        for (Long sessionId : sessionIds) {
            try {
                examSessionService.autoSubmitIfExpired(sessionId);
            } catch (Exception e) {
                log.error("考试到期自动交卷失败：sessionId={}", sessionId, e);
            }
        }
    }
}
