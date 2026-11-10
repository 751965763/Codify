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
 * 用户实体，对应数据库表 {@code `user`}。
 *
 * <p>注意：user 为 MySQL 保留字，表名使用反引号；passwordEnc 永不返回前端。
 * 审计字段 createdAt/updatedAt 由 {@code AuditMetaObjectHandler} 与基类兜底逻辑自动填充。
 */
@Getter
@Setter
@TableName("`user`")
public class User implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("username")
    private String username;

    @TableField("nickname")
    private String nickname;

    @TableField("password_enc")
    private String passwordEnc;

    @TableField("status")
    private Integer status = 1;

    @TableField("email")
    private String email;

    @TableField("phone")
    private String phone;

    @TableField("last_login_time")
    private LocalDateTime lastLoginTime;

    @TableField("login_fail_count")
    private Integer loginFailCount = 0;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableField("created_by")
    private Long createdBy;

    @TableField("org_id")
    private Long orgId;
}
