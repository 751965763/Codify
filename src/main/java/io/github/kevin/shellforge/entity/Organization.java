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
 * 组织实体，对应数据库表 {@code organization}。
 *
 * <p>组织为单级扁平结构，不做父子树。与 {@code `user`} 通过 {@code user.org_id} 软关联，
 * 不加强制外键，删除前由 service 层校验归属用户数。审计字段由框架自动填充。
 */
@Getter
@Setter
@TableName("organization")
public class Organization implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("name")
    private String name;

    @TableField("code")
    private String code;

    @TableField("description")
    private String description;

    @TableField("status")
    private Integer status = 1;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
