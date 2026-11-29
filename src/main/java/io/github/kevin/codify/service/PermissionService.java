package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.PermissionCreateRequest;
import io.github.kevin.codify.web.dto.resp.PermissionDTO;
import io.github.kevin.codify.web.dto.req.PermissionUpdateRequest;
import io.github.kevin.codify.web.dto.resp.SysMenuDTO;
import java.util.List;

/**
 * 权限业务服务接口（RBAC，V8 简化）。
 *
 * <p>V8 仅保留 BUTTON 类型权限，通过 menuId 关联到 sys_menu 菜单节点。
 */
public interface PermissionService {

    /** 分页查询权限（按名称/编码搜索）。 */
    PageResult<PermissionDTO> page(String keyword, long current, long size);

    /** 全部权限列表（扁平）。 */
    List<PermissionDTO> list();

    /**
     * 权限树。
     *
     * @deprecated V8 权限管理不再使用三级自关联树（MODULE/MENU/BUTTON 已拆分到 sys_menu）。
     *             保留接口以兼容旧调用方，返回空列表。请改用 SysMenuService.tree() + listByMenuId()。
     */
    @Deprecated
    List<PermissionDTO> tree();

    /** 菜单树并为每个菜单节点附加按钮权限。 */
    List<SysMenuDTO> menuTreeWithButtons();

    /** 按菜单ID查询该菜单下的所有按钮权限。 */
    List<PermissionDTO> listByMenuId(Long menuId);

    /** 创建按钮权限（type 固定为 BUTTON，code 唯一）。 */
    PermissionDTO create(PermissionCreateRequest request);

    /** 更新按钮权限。 */
    PermissionDTO update(Long id, PermissionUpdateRequest request);

    /** 删除按钮权限（级联清理角色-权限关联）。 */
    void delete(Long id);
}
