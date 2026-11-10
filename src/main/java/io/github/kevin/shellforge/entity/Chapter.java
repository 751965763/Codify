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
 * 学习章节实体（扁平有序，按 {@code sort} 升序展示即解锁顺序）。全局共享，不按用户隔离。
 */
@Getter
@Setter
@TableName("chapter")
public class Chapter implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("name")
    private String name;

    @TableField("description")
    private String description;

    @TableField("sort")
    private Integer sort = 0;

    @TableField("status")
    private Integer status = 1;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
