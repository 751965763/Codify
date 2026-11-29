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
 * ShareComment 实体（SRS share_comment）。
 */
@Getter
@Setter
@TableName("share_comment")
public class ShareComment {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("help_request_id")
    private Long helpRequestId;

    @TableField("file_path")
    private String filePath;

    @TableField("line_no")
    private Integer lineNo;

    @TableField("content")
    private String content;

    @TableField("author_id")
    private Long authorId;

    @TableField("parent_id")
    private Long parentId;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
