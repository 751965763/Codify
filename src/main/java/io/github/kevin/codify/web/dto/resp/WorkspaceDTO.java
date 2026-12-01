package io.github.kevin.codify.web.dto.resp;

/** Public workspace projection matching the existing workspace response contract. */
public record WorkspaceDTO(Long courseId, String lastActiveAt, String namespace,
                           String previewDomain, String runtimeMode, String ideMode,
                           Long sizeBytes, Long id, String entryPath) {
}
