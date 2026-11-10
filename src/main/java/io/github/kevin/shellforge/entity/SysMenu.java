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
 * 菜单实体，对应数据库表 {@code sys_menu}。
 *
 * <p>V8 新增：独立菜单管理表，承载模块→菜单两级自关联树。
 * parent_id IS NULL 为模块节点（module_name + module_icon 填写），
 * parent_id IS NOT NULL 为菜单节点（menu_name + menu_path 填写）。
 */
@Getter
@Setter
@TableName("sys_menu")
public class SysMenu implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 模块名称（仅 parentId IS NULL 的模块节点填写） */
    @TableField("module_name")
    private String moduleName;

    /** 模块图标组件名（如 SettingOutlined，仅模块节点填写） */
    @TableField("module_icon")
    private String moduleIcon;

    /** 菜单名称（仅 parentId>0 的菜单节点填写） */
    @TableField("menu_name")
    private String menuName;

    /** 菜单路由路径（如 /system/user，仅菜单节点填写） */
    @TableField("menu_path")
    private String menuPath;

    /** 前端组件路径（相对 views/，如 'system/user/index'；模块节点为 'BasicLayout'） */
    @TableField("component")
    private String component;

    /** 父节点ID，0=根模块，自关联FK→sys_menu.id */
    @TableField("parent_id")
    private Long parentId;

    /** 排序号（同级内从小到大排列） */
    @TableField("sort")
    private Integer sort;

    /** 状态：1=启用，0=禁用 */
    @TableField("status")
    private Integer status;

    /** 创建时间 */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间 */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
