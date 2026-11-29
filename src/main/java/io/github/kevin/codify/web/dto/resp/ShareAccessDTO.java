package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.workspace.HelpRequestService.ErrorItem;
import io.github.kevin.codify.workspace.ShareAccessService.ShareFile;
import java.util.List;

/** Read-only share-page context. */
public record ShareAccessDTO(Long helpRequestId, String title, String description, String status,
                             String errorTags, Integer maskedCount, Integer excludedCount,
                             String contextJson, String viewport, String pageCaptureKey,
                             List<ShareFile> files, String viewerName, boolean viewerIsTeacher,
                             String downloadUrl, String reproduceUrl, List<ErrorItem> errors) {
}
