package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.resp.MenuNode;
import io.github.kevin.codify.web.dto.req.SysMenuCreateRequest;
import io.github.kevin.codify.web.dto.resp.SysMenuDTO;
import io.github.kevin.codify.web.dto.req.SysMenuUpdateRequest;
import java.util.List;

/**
 * 菜单管理业务服务接口（V8 新增）。
 *
 * <p>提供模块→菜单两级树的查询与 CRUD 操作。
 * 树形结构由 parent_id 自关联实现。
 */
public interface SysMenuService {

    /**
     * 查询完整菜单树（模块→菜单两级）。
     *
     * @return 模块节点列表（每个模块下挂载子菜单），按 sort 升序
     */
    List<SysMenuDTO> tree();

    /**
     * 查询所有菜单节点（扁平列表，含模块和菜单节点），按 parent_id + sort 升序。
     *
     * @return 所有菜单节点列表
     */
    List<SysMenuDTO> list();

    /** Enabled menu tree visible to the current authenticated user. */
    List<MenuNode> visibleTree();

    /**
     * 创建模块或菜单节点。
     *
     * @param request 创建请求（含节点类型校验）
     * @return 创建后的菜单节点 DTO
     */
    SysMenuDTO create(SysMenuCreateRequest request);

    /**
     * 部分更新模块或菜单节点。
     *
     * @param id      菜单节点 ID
     * @param request 更新请求（仅非空字段生效）
     * @return 更新后的菜单节点 DTO
     */
    SysMenuDTO update(Long id, SysMenuUpdateRequest request);

    /**
     * 删除菜单节点（级联删除子菜单 + 关联按钮权限，由 DB 层 CASCADE 保证）。
     *
     * @param id 菜单节点 ID
     */
    void delete(Long id);
}
