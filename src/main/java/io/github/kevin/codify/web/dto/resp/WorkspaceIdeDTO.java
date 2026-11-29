package io.github.kevin.codify.web.dto.resp;

/** IDE session launch result. */
public record WorkspaceIdeDTO(String mode, String url, Long heartbeatSeconds) {
}
