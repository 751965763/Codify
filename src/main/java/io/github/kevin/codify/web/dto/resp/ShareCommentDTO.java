package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Public share comment projection. */
public record ShareCommentDTO(Long id, Long helpRequestId, String filePath, Integer lineNo,
                              String content, Long authorId, Long parentId,
                              LocalDateTime createdAt) {
}
