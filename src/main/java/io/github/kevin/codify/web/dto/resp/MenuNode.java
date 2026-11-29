package io.github.kevin.codify.web.dto.resp;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 菜单树节点，V8 起数据源从 permission 表切换到 sys_menu 表。
 *
 * <p>V1.2 扩展：新增 component / redirect / order / icon / hideInMenu 字段，
 * 兼容 Vben backend 模式的 RouteRecordStringComponent 格式，支撑动态路由生成。
 */
@Getter
@Setter
public class MenuNode {

    private Long id;
    private String name;
    private String code;
    private Long parentId;
    private String resource;

    /** V8 新增：模块名称（仅模块节点，对应 sys_menu.module_name） */
    private String moduleName;

    /** V8 新增：模块图标组件名（仅模块节点，对应 sys_menu.module_icon） */
    private String moduleIcon;

    /** V8 新增：菜单路由路径（仅菜单节点，对应 sys_menu.menu_path） */
    private String menuPath;

    /** V8 新增：是否为模块节点（parent_id=0） */
    private Boolean isModule;

    /** V1.2 新增：前端组件路径（相对 views/，如 'system/user/index'；模块节点为 'BasicLayout'） */
    private String component;

    /** V1.2 新增：路由重定向路径（模块节点重定向到第一个子菜单） */
    private String redirect;

    /** V1.2 新增：排序号（对应 sys_menu.sort，用于前端路由 meta.order） */
    private Integer order;

    /** V1.2 新增：图标名（模块用 module_icon，菜单用 lucide 图标名） */
    private String icon;

    /** V1.2 新增：是否在菜单中隐藏（详情页等） */
    private Boolean hideInMenu;

    private List<MenuNode> children = new ArrayList<>();
}
