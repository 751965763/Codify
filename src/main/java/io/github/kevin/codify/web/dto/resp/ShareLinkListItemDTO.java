package io.github.kevin.codify.web.dto.resp;

/** Share-link response used by creation and share-url endpoints. */
public record ShareLinkListItemDTO(Long id, String shortCode, String expiresAt, String scope) {
}
