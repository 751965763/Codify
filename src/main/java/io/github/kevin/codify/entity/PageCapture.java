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
 * PageCapture 实体（SRS page_capture）。
 */
@Getter
@Setter
@TableName("page_capture")
public class PageCapture {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("help_request_id")
    private Long helpRequestId;

    @TableField("snapshot_id")
    private Long snapshotId;

    @TableField("storage_key")
    private String storageKey;

    @TableField("viewport")
    private String viewport;

    @TableField("dom_digest")
    private String domDigest;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
