package io.github.kevin.codify.mapper.projection;

/** 某个提交的附件数量（教师端列表展示用）。 */
public record SubmissionAttachmentCount(Long submissionId, Integer attachmentCount) {
}
