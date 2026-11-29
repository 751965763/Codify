package io.github.kevin.codify.web.dto.resp;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 权限数据传输对象（V1.2 扩展）。
 *
 * <p>V1.2 变更：
 * <ul>
 *   <li>恢复 type 字段：支持 'MENU'（菜单访问权限）和 'BUTTON'（按钮操作权限）</li>
 *   <li>权限管理页同时展示 MENU 和 BUTTON 两类权限</li>
 * </ul>
 *
 * <p>V8 原有：
 * <ul>
 *   <li>menuId（FK→sys_menu.id）+ menuName（冗余字段，便于前端展示菜单归属）</li>
 * </ul>
 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PermissionDTO {

    private Long id;

    /** 权限码（扁平格式，如 host:add 或 menu:35） */
    private String code;

    /** 权限名称（如"新增主机"或"菜单:用户管理"） */
    private String name;

    /** 权限类型：'MENU'（菜单访问权限）或 'BUTTON'（按钮操作权限） */
    private String type;

    /** 所属菜单ID（FK→sys_menu.id） */
    private Long menuId;

    /** 所属菜单名称（冗余字段，便于前端列表展示） */
    private String menuName;

    /** 排序号 */
    private Integer sort;

    /** 状态：1=启用，0=禁用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /**
     * 子节点列表。
     *
     * @deprecated V8 权限管理不再使用三级树，后端不再填充此字段。
     *             保留仅为旧前端兼容，新前端不应依赖此字段。
     */
    @Deprecated
    private List<PermissionDTO> children = new ArrayList<>();
}
