package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Public assignment projection. */
public record EduAssignmentDTO(Long id, Long courseId, String title, String description,
                               String templatePath, String cdnAllowlist, LocalDateTime deadline,
                               Integer allowLate, Integer maxAttempts, Integer engineeringMode,
                               Integer status, Long createdBy, LocalDateTime createdAt) {
}
