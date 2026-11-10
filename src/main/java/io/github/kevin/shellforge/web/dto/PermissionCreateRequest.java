package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建权限请求体（V1.2 扩展）。
 *
 * <p>V1.2 变更：恢复 type 字段，支持 'MENU' 和 'BUTTON' 两种类型。
 *
 * <p>V8 原有：
 * <ul>
 *   <li>menuId（必填，FK→sys_menu.id，必须指向菜单节点）</li>
 * </ul>
 */
@Getter
@Setter
public class PermissionCreateRequest {

    @NotBlank(message = "权限编码不能为空")
    private String code;

    @NotBlank(message = "权限名称不能为空")
    private String name;

    /** 权限类型：'MENU'（菜单访问权限）或 'BUTTON'（按钮操作权限），默认 'BUTTON' */
    private String type;

    /** 所属菜单ID（FK→sys_menu.id，必须指向 parent_id>0 的菜单节点） */
    @NotNull(message = "所属菜单ID不能为空")
    private Long menuId;

    /** 排序号（默认 0） */
    private Integer sort;

    /** 状态：1=启用，0=禁用（默认 1） */
    private Integer status;
}
