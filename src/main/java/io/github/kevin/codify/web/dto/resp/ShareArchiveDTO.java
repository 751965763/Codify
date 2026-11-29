package io.github.kevin.codify.web.dto.resp;

/** Downloadable share archive. */
public record ShareArchiveDTO(byte[] content, String filename) {
}
