package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;

public record SubmissionDetailRow(Long id, Long assignmentId, Long snapshotId, Long studentId,
                                  String username, String nickname, Integer attemptNo, String gitCommit,
                                  String status, String lateReason, Integer score, String comment,
                                  Integer fileCount, Long sizeBytes, LocalDateTime submittedAt,
                                  LocalDateTime gradedAt, String scoreSource,
                                  String syncStatus, String syncFailReason,
                                  LocalDateTime syncedAt) {
}
