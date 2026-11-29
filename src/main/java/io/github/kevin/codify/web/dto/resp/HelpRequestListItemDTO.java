package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Help-request list card enriched with course, student and valid share code. */
public record HelpRequestListItemDTO(Long id, Long workspaceId, Long courseId, String courseName,
                                     Long studentId, String studentName, String title,
                                     String description, String errorTags, String status,
                                     Integer maskedCount, Integer excludedCount, Long snapshotId,
                                     LocalDateTime createdAt, String shareCode) {
}
