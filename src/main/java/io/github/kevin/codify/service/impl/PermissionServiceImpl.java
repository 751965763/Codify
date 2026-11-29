package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.PermissionConvertMapper;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.entity.SysMenu;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.mapper.SysMenuMapper;
import io.github.kevin.codify.security.RbacMutationPolicy;
import io.github.kevin.codify.service.PermissionService;
import io.github.kevin.codify.service.SysMenuService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.PermissionCreateRequest;
import io.github.kevin.codify.web.dto.resp.PermissionDTO;
import io.github.kevin.codify.web.dto.req.PermissionUpdateRequest;
import io.github.kevin.codify.web.dto.resp.SysMenuDTO;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 权限业务服务实现（继承 {@link AbstractCrudService}，RBAC，V8 简化）。
 *
 * <p>V8 核心变更：
 * <ul>
 *   <li>权限仅保留 BUTTON 类型（type 默认 BUTTON），通过 menuId 关联 sys_menu 菜单节点</li>
 *   <li>废弃 tree() 方法（三级自关联树已拆分为 sys_menu + permission）</li>
 *   <li>新增 listByMenuId(Long) 按菜单查询按钮权限</li>
 *   <li>create 校验 menuId 必须指向菜单节点（parent_id>0）</li>
 *   <li>toDTO 批量查 sys_menu 获取 menuName，避免 N+1</li>
 * </ul>
 */
@Service
public class PermissionServiceImpl
        extends AbstractCrudService<Permission, PermissionDTO, PermissionCreateRequest, PermissionUpdateRequest>
        implements PermissionService {

    private final RolePermissionMapper rolePermissionMapper;
    private final SysMenuMapper sysMenuMapper;
    private final PermissionConvertMapper permissionConvertMapper;
    private final SysMenuService sysMenuService;
    private final RbacMutationPolicy rbacMutationPolicy;

    public PermissionServiceImpl(PermissionMapper mapper, RolePermissionMapper rolePermissionMapper,
                                 SysMenuMapper sysMenuMapper, PermissionConvertMapper permissionConvertMapper,
                                 SysMenuService sysMenuService, RbacMutationPolicy rbacMutationPolicy) {
        super(mapper);
        this.rolePermissionMapper = rolePermissionMapper;
        this.sysMenuMapper = sysMenuMapper;
        this.permissionConvertMapper = permissionConvertMapper;
        this.sysMenuService = sysMenuService;
        this.rbacMutationPolicy = rbacMutationPolicy;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "权限";
    }

    @Override
    protected PermissionDTO toDTO(Permission permission) {
        return toDTOWithMenuName(permission, resolveMenuName(permission.getMenuId()));
    }

    @Override
    protected Permission toCreateEntity(PermissionCreateRequest request) {
        Permission permission = permissionConvertMapper.toEntity(request);
        // V1.2: type 可为 MENU 或 BUTTON，默认 BUTTON
        if (permission.getType() == null || permission.getType().isBlank()) {
            permission.setType("BUTTON");
        }
        if (permission.getSort() == null) {
            permission.setSort(0);
        }
        if (permission.getStatus() == null) {
            permission.setStatus(1);
        }
        return permission;
    }

    @Override
    protected void applyUpdate(PermissionUpdateRequest request, Permission permission) {
        permissionConvertMapper.applyUpdate(request, permission);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(PermissionCreateRequest request) {
        rbacMutationPolicy.assertPermissionCodeAllowed(request.getCode());
        // 1. 校验权限码唯一性
        if (baseMapper.selectOne(
                new LambdaQueryWrapper<Permission>().eq(Permission::getCode, request.getCode())) != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "权限编码已存在: " + request.getCode());
        }
        // 2. 校验 menuId 必须指向菜单节点（parent_id > 0）
        validateMenuIsLeafNode(request.getMenuId());
    }

    @Override
    protected void beforeUpdate(PermissionUpdateRequest request, Permission permission) {
        if (request.getCode() != null) {
            rbacMutationPolicy.assertPermissionCodeAllowed(request.getCode());
        }
        if (request.getMenuId() != null) {
            validateMenuIsLeafNode(request.getMenuId());
        }
    }

    @Override
    protected void beforeDelete(Permission permission) {
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getPermissionId, permission.getId()));
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public PageResult<PermissionDTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<Permission> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Permission::getName, keyword)
                    .or()
                    .like(Permission::getCode, keyword));
        }
        wrapper.orderByAsc(Permission::getSort).orderByDesc(Permission::getId);
        IPage<Permission> page = page(current, size, wrapper);

        Page<PermissionDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toDTOList(page.getRecords()));
        return PageResult.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionDTO> list() {
        List<Permission> permissions = baseMapper.selectList(
                new LambdaQueryWrapper<Permission>().orderByAsc(Permission::getSort).orderByDesc(Permission::getId));
        return toDTOList(permissions);
    }

    /**
     * @deprecated V8 权限管理不再使用三级树。请使用 SysMenuService.tree() + 本类 listByMenuId()。
     */
    @Override
    @Deprecated
    @Transactional(readOnly = true)
    public List<PermissionDTO> tree() {
        // V8 不再构建三级树，返回空列表供旧调用方兼容
        return Collections.emptyList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SysMenuDTO> menuTreeWithButtons() {
        List<SysMenuDTO> tree = sysMenuService.tree();
        attachButtons(tree);
        return tree;
    }

    private void attachButtons(List<SysMenuDTO> nodes) {
        if (nodes == null) {
            return;
        }
        for (SysMenuDTO node : nodes) {
            if (node.getParentId() != null && node.getParentId() > 0) {
                node.setButtons(listByMenuId(node.getId()));
            }
            if (node.getChildren() != null && !node.getChildren().isEmpty()) {
                attachButtons(node.getChildren());
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionDTO> listByMenuId(Long menuId) {
        if (menuId == null) {
            return Collections.emptyList();
        }
        List<Permission> permissions = baseMapper.selectList(
                new LambdaQueryWrapper<Permission>().eq(Permission::getMenuId, menuId)
                        .orderByAsc(Permission::getSort).orderByDesc(Permission::getId));
        return toDTOList(permissions);
    }

    // ==================== 私有辅助方法 ====================

    /**
     * 校验 menuId 指向的菜单节点必须为叶子菜单节点（parent_id > 0）。
     */
    private void validateMenuIsLeafNode(Long menuId) {
        SysMenu menu = sysMenuMapper.selectById(menuId);
        if (menu == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "所属菜单不存在: " + menuId);
        }
        if (menu.getParentId() == null || menu.getParentId() == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "按钮权限必须挂载到菜单节点下，不支持直接挂载到模块节点");
        }
    }

    /**
     * 批量转换 Permission → PermissionDTO，一次性批量查 menuName（防 N+1）。
     */
    @Override
    protected List<PermissionDTO> toDTOList(List<Permission> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> menuIds = permissions.stream()
                .map(Permission::getMenuId)
                .filter(mid -> mid != null && mid > 0)
                .collect(Collectors.toSet());
        Map<Long, String> menuNameMap = new HashMap<>();
        if (!menuIds.isEmpty()) {
            List<SysMenu> menus = sysMenuMapper.selectBatchIds(menuIds);
            for (SysMenu m : menus) {
                menuNameMap.put(m.getId(), m.getMenuName());
            }
        }
        return permissions.stream()
                .map(p -> toDTOWithMenuName(p, menuNameMap.get(p.getMenuId())))
                .toList();
    }

    /**
     * 单条转换（含单独查 menuName），用于 create/update/getOne 返回值。
     */
    private String resolveMenuName(Long menuId) {
        if (menuId == null) {
            return null;
        }
        SysMenu menu = sysMenuMapper.selectById(menuId);
        return menu == null ? null : menu.getMenuName();
    }

    /**
     * 核心转换：Permission Entity → PermissionDTO（menuName 由调用方传入）。
     */
    private PermissionDTO toDTOWithMenuName(Permission permission, String menuName) {
        PermissionDTO dto = permissionConvertMapper.toDTO(permission);
        dto.setMenuName(menuName);
        return dto;
    }
}
