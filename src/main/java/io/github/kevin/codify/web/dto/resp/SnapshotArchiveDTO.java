package io.github.kevin.codify.web.dto.resp;

/** Downloadable snapshot archive. */
public record SnapshotArchiveDTO(byte[] content, String filename) {
}
