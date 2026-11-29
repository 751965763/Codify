package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Public help-request projection. */
public record HelpRequestDTO(Long id, Long workspaceId, Long studentId, Long courseId,
                             Long snapshotId, String title, String description, String errorTags,
                             String status, Long assigneeId, String archiveKey,
                             String archiveStatus, String pageCaptureKey, String domDigest,
                             String viewport, String contextJson, Integer maskedCount,
                             Integer excludedCount, LocalDateTime createdAt) {
}
