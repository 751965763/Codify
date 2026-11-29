package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Public snapshot metadata projection. */
public record SnapshotDTO(Long id, Long workspaceId, String type, String label, String storageKey,
                          String archiveStatus, String archiveFailReason, String gitCommit,
                          Integer fileCount, Long sizeBytes, LocalDateTime createdAt) {
}
