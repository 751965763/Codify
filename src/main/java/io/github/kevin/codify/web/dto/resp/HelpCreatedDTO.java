package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkDTO;

/** Help-request creation result. */
public record HelpCreatedDTO(HelpRequestDTO helpRequest, ShareLinkDTO shareLink, String shareUrl) {
}
