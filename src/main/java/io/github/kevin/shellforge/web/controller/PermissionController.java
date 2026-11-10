package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.service.PermissionService;
import io.github.kevin.shellforge.service.SysMenuService;
import io.github.kevin.shellforge.web.dto.PermissionCreateRequest;
import io.github.kevin.shellforge.web.dto.PermissionDTO;
import io.github.kevin.shellforge.web.dto.PermissionUpdateRequest;
import io.github.kevin.shellforge.web.dto.SysMenuDTO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限控制器（RBAC，V8 适配）。
 *
 * <p>V8 变更：
 * <ul>
 *   <li>移除依赖 parentId / resource / icon 字段</li>
 *   <li>新增 {@code GET /api/permissions/menu/{menuId}} 按菜单查询按钮权限</li>
 *   <li>{@code GET /api/permissions/tree} 改为返回菜单树 + 每节点下 BUTTON 列表</li>
 *   <li>POST/PUT 请求体适配 V8 PermissionCreateRequest/UpdateRequest（menuId 替代 parentId）</li>
 *   <li>所有 @SaCheckPermission 权限码不变</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;
    private final SysMenuService sysMenuService;

    @SaCheckPermission("permission:list")
    @GetMapping
    public R<IPage<PermissionDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(permissionService.page(keyword, current, size));
    }

    @SaCheckPermission("permission:list")
    @GetMapping("/all")
    public R<List<PermissionDTO>> all() {
        return R.ok(permissionService.list());
    }

    /**
     * 权限管理页左树：返回菜单树 + 每菜单节点下附加 BUTTON 权限列表。
     *
     * <p>与旧版三级树不同：旧版 permission 表自关联 MODULE→MENU→BUTTON；
     * V8 改为从 sys_menu 读取模块→菜单树，再为每个菜单节点查询其 BUTTON 权限。
     * 返回结构中，菜单节点的 {@link SysMenuDTO#getButtons()} 字段填充按钮权限列表。
     *
     * @return 菜单树（模块→菜单，菜单节点含 buttons 权限列表）
     */
    @SaCheckPermission("permission:list")
    @GetMapping("/tree")
    public R<List<SysMenuDTO>> tree() {
        List<SysMenuDTO> menuTree = sysMenuService.tree();
        attachButtons(menuTree);
        return R.ok(menuTree);
    }

    /**
     * 按菜单ID查询该菜单下的所有按钮权限。
     *
     * @param menuId 菜单节点ID（sys_menu.id，必须指向 parent_id>0 的菜单节点）
     * @return 按钮权限列表（按 sort 升序）
     */
    @SaCheckPermission("permission:list")
    @GetMapping("/menu/{menuId}")
    public R<List<PermissionDTO>> listByMenuId(@PathVariable Long menuId) {
        return R.ok(permissionService.listByMenuId(menuId));
    }

    @SaCheckPermission("permission:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增权限", menuName = "权限管理")
    @PostMapping
    public R<PermissionDTO> create(@Valid @RequestBody PermissionCreateRequest request) {
        return R.ok(permissionService.create(request));
    }

    @SaCheckPermission("permission:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改权限", menuName = "权限管理")
    @PutMapping("/{id}")
    public R<PermissionDTO> update(
            @PathVariable Long id, @Valid @RequestBody PermissionUpdateRequest request) {
        return R.ok(permissionService.update(id, request));
    }

    @SaCheckPermission("permission:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除权限", menuName = "权限管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        permissionService.delete(id);
        return R.ok();
    }

    /**
     * 递归遍历菜单树，为每个菜单节点（parentId > 0）附加其按钮权限列表。
     */
    private void attachButtons(List<SysMenuDTO> nodes) {
        if (nodes == null) {
            return;
        }
        for (SysMenuDTO node : nodes) {
            // 菜单节点（parentId > 0）附加 BUTTON 权限
            if (node.getParentId() != null && node.getParentId() > 0) {
                node.setButtons(permissionService.listByMenuId(node.getId()));
            }
            if (node.getChildren() != null && !node.getChildren().isEmpty()) {
                attachButtons(node.getChildren());
            }
        }
    }
}
