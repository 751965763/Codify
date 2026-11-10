package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.github.kevin.shellforge.common.HasAudit;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 学习卡片实体，对应数据库表 {@code learning_card}。
 */
@Getter
@Setter
@TableName("learning_card")
public class LearningCard implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("title")
    private String title;

    @TableField("content")
    private String content;

    @TableField("difficulty")
    private String difficulty;

    @TableField("tags")
    private String tags;

    /** 背景色（CSS 渐变字符串，如 linear-gradient(135deg, #e0f0ff, #b0d8ff)） */
    @TableField("bg_color")
    private String bgColor;

    @TableField("status")
    private Integer status = 1;

    @TableField("chapter_id")
    private Long chapterId;

    @TableField("required_duration_sec")
    private Integer requiredDurationSec;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
