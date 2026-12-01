package io.github.kevin.codify.web.dto.resp;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;

/** 当前用户可见的站内消息。 */
public record MessageDTO(Long id, String type, String title, String content,
                        JsonNode payload, boolean read, LocalDateTime createdAt) {
}
