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
 * 权限实体，对应数据库表 {@code permission}。
 *
 * <p>V1.2 扩展：支持 MENU 和 BUTTON 两种类型。
 * <ul>
 *   <li>{@code MENU} — 菜单访问权限，通过 menuId（FK→sys_menu.id）关联到菜单节点</li>
 *   <li>{@code BUTTON} — 按钮操作权限，通过 menuId 关联到所属菜单节点</li>
 * </ul>
 * 菜单可见性由用户是否拥有对应 MENU 权限决定；按钮显隐由 BUTTON 权限码控制。
 */
@Getter
@Setter
@TableName("permission")
public class Permission implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("code")
    private String code;

    @TableField("name")
    private String name;

    /** 权限类型：'MENU'（菜单访问权限）或 'BUTTON'（按钮操作权限） */
    @TableField("type")
    private String type;

    /** 所属菜单ID（FK→sys_menu.id），MENU 和 BUTTON 类型均通过此字段关联菜单节点 */
    @TableField("menu_id")
    private Long menuId;

    @TableField("sort")
    private Integer sort;

    @TableField("status")
    private Integer status = 1;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
