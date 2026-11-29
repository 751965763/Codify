package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.PermissionDTO;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 菜单数据传输对象（V8 新增）。
 *
 * <p>承载模块→菜单两级树结构，children 用于树形渲染。
 * buttons 字段仅在权限管理页的 tree 端点中填充（每菜单节点下附加其按钮权限列表）。
 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SysMenuDTO {

    private Long id;

    /** 模块名称（仅模块节点填写） */
    private String moduleName;

    /** 模块图标组件名（仅模块节点填写） */
    private String moduleIcon;

    /** 菜单名称（仅菜单节点填写） */
    private String menuName;

    /** 菜单路由路径（仅菜单节点填写） */
    private String menuPath;

    /** 前端组件路径（相对 views/，如 'system/user/index'；模块节点为 'BasicLayout'） */
    private String component;

    /** 父节点ID，0=根模块 */
    private Long parentId;

    /** 排序号 */
    private Integer sort;

    /** 状态：1=启用，0=禁用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 子节点（模块→菜单两级树），使用可变列表支持树构建 */
    private List<SysMenuDTO> children = new ArrayList<>();

    /** 按钮权限列表（仅在 /api/permissions/tree 中为菜单节点填充，其他场景为 null） */
    private List<PermissionDTO> buttons;
}
