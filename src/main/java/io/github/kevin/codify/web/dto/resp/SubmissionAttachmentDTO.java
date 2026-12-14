package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/**
 * 作业附件（V1.3）。
 *
 * <p>{@code previewKind} 决定前端渲染方式：DOCX / PDF / IMAGE / MARKDOWN / TEXT 直接预览，
 * OTHER 只提供下载。{@code submissionId} 为空表示尚未随提交绑定。</p>
 */
public record SubmissionAttachmentDTO(Long id, Long submissionId, String fileName, String extension,
                                      String previewKind, String contentType, Long sizeBytes,
                                      LocalDateTime createdAt) {
}
