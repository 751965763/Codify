package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 更新权限请求体（V8 简化，部分更新）。
 *
 * <p>V8 变更：移除 type / resource / parentId / icon，新增 menuId。
 * 所有字段均可为空（仅更新非空字段）。
 */
@Getter
@Setter
public class PermissionUpdateRequest {

    /** 权限编码 */
    private String code;

    /** 按钮功能名称 */
    private String name;

    /** 所属菜单ID（FK→sys_menu.id） */
    private Long menuId;

    /** 排序号 */
    private Integer sort;

    /** 状态：1=启用，0=禁用 */
    private Integer status;
}
