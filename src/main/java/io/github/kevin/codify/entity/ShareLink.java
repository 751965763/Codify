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
 * ShareLink 实体（SRS share_link）。
 */
@Getter
@Setter
@TableName("share_link")
public class ShareLink {

    // ===== 状态常量 =====
    public static final String SCOPE_SELF = "SELF";
    public static final String SCOPE_COURSE_STAFF = "COURSE_STAFF";
    public static final String SCOPE_PASSWORD = "PASSWORD";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("help_request_id")
    private Long helpRequestId;

    @TableField("short_code")
    private String shortCode;

    @TableField("scope")
    private String scope;

    @TableField("password_hash")
    private String passwordHash;

    @TableField("allow_download")
    private Integer allowDownload;

    @TableField("expires_at")
    private LocalDateTime expiresAt;

    @TableField("revoked")
    private Integer revoked;

    @TableField("view_count")
    private Integer viewCount;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
