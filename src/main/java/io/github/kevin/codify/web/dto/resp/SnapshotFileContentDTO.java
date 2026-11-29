package io.github.kevin.codify.web.dto.resp;

/** File content read from a historical snapshot. */
public record SnapshotFileContentDTO(String path, String content) {
}
