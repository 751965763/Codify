package io.github.kevin.codify.web.dto.resp;

/** Downloadable workspace archive. */
public record WorkspaceArchiveDTO(byte[] content, String filename) {
}
