package io.github.kevin.codify.web.dto.resp;

/** Downloadable submission archive. */
public record SubmissionArchiveDTO(byte[] content, String filename) {
}
