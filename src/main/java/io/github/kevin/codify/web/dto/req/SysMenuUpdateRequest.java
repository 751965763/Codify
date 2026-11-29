package io.github.kevin.codify.web.dto.req;

import lombok.Getter;
import lombok.Setter;

/**
 * 更新菜单/模块请求体（V8 新增，部分更新）。
 *
 * <p>所有字段均可为空（仅更新非空字段）。
 * 不支持修改 parentId（移动节点），如需移动请删后重建。
 */
@Getter
@Setter
public class SysMenuUpdateRequest {

    /** 模块名称（仅模块节点） */
    private String moduleName;

    /** 模块图标组件名（仅模块节点） */
    private String moduleIcon;

    /** 菜单名称（仅菜单节点） */
    private String menuName;

    /** 菜单路由路径（仅菜单节点） */
    private String menuPath;

    /** 前端组件路径（仅菜单节点） */
    private String component;

    /** 排序号 */
    private Integer sort;

    /** 状态：1=启用，0=禁用 */
    private Integer status;
}
