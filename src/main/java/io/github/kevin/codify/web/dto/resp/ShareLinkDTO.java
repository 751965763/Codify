package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** Public share-link projection; password hashes are never exposed. */
public record ShareLinkDTO(Long id, Long helpRequestId, String shortCode, String scope,
                           Integer allowDownload, LocalDateTime expiresAt, Integer revoked,
                           Integer viewCount, Long createdBy, LocalDateTime createdAt) {
}
