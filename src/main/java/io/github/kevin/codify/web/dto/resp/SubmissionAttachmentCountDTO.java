package io.github.kevin.codify.web.dto.resp;

/** 某个提交的附件数量（教师端提交列表展示「附件 N」）。 */
public record SubmissionAttachmentCountDTO(Long submissionId, Integer attachmentCount) {
}
