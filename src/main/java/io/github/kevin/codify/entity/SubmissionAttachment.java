package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 作业提交附件（V23，V1.3）。
 *
 * <p>提交仍以代码快照为必要条件，附件只是可选的说明文档。{@code submissionId} 为空表示
 * 「已上传、待提交」的临时态；提交事务内回填后冻结，不再允许修改或删除。</p>
 */
@Getter
@Setter
@TableName("edu_submission_attachment")
public class SubmissionAttachment {

    /** 浏览器可直接渲染的 Word 文档。 */
    public static final String KIND_DOCX = "DOCX";
    public static final String KIND_PDF = "PDF";
    public static final String KIND_IMAGE = "IMAGE";
    public static final String KIND_MARKDOWN = "MARKDOWN";
    public static final String KIND_TEXT = "TEXT";
    /** 旧版 Office、压缩包等：只提供下载。 */
    public static final String KIND_OTHER = "OTHER";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("assignment_id")
    private Long assignmentId;

    /** 空 = 已上传未提交（临时态）。 */
    @TableField("submission_id")
    private Long submissionId;

    @TableField("uploader_id")
    private Long uploaderId;

    @TableField("file_name")
    private String fileName;

    @TableField("stored_path")
    private String storedPath;

    @TableField("extension")
    private String extension;

    @TableField("preview_kind")
    private String previewKind;

    @TableField("content_type")
    private String contentType;

    @TableField("size_bytes")
    private Long sizeBytes;

    @TableField("sha256")
    private String sha256;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
