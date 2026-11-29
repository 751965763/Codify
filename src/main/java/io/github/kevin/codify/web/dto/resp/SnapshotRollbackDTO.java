package io.github.kevin.codify.web.dto.resp;

/** Public rollback result. */
public record SnapshotRollbackDTO(Long guardSnapshotId, String guardCommit, String message) {
}
