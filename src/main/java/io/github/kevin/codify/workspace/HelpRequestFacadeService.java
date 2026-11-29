package io.github.kevin.codify.workspace;

import io.github.kevin.codify.web.dto.resp.HelpCreatedDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestListItemDTO;
import io.github.kevin.codify.web.dto.resp.PreviewFileDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkListItemDTO;
import java.io.IOException;
import java.util.List;

/** Authorized DTO boundary for help-request workflows. */
public interface HelpRequestFacadeService {
    HelpRequestService.CollectPreview collect(Long workspaceId);

    HelpCreatedDTO create(Long workspaceId, String title, String description, String contextJson,
                          String viewport, String domDigest, String pageCaptureDataUrl,
                          List<String> maskedPaths, List<String> excludedPaths) throws IOException;

    List<HelpRequestListItemDTO> list(Long courseId, String status);

    HelpRequestDTO get(Long id);

    PreviewFileDTO readPreviewFile(Long id, String path) throws IOException;

    HelpRequestDTO changeStatus(Long id, String status);

    ShareCommentDTO addComment(Long id, String filePath, Integer lineNo,
                               String content, Long parentId);

    List<ShareCommentDTO> comments(Long id);

    ShareLinkListItemDTO shareUrl(Long id);

    ShareLinkListItemDTO createShareLink(Long id, String scope, String password,
                                         Integer expiresInHours, Boolean allowDownload);

    void revokeShareLink(Long linkId);
}
