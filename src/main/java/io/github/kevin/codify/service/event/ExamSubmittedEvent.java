package io.github.kevin.codify.service.event;

public record ExamSubmittedEvent(Long sessionId, Long userId) {
}
