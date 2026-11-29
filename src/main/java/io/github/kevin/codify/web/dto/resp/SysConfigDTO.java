package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Public platform configuration projection. */
public record SysConfigDTO(Long id, String configKey, String configValue, String description,
                           Long updatedBy, LocalDateTime updatedAt) {
}
