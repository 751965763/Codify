package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.SysMenuService;
import io.github.kevin.codify.web.dto.req.SysMenuCreateRequest;
import io.github.kevin.codify.web.dto.resp.SysMenuDTO;
import io.github.kevin.codify.web.dto.req.SysMenuUpdateRequest;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 菜单管理控制器（V8 新增）。
 *
 * <p>端点区分：
 * <ul>
 *   <li>{@code GET /api/menu/tree} — 菜单管理视图，需 {@code menu:list} 权限</li>
 *   <li>{@code /api/menu/admin/**} — 管理端点，受 {@code @SaCheckPermission} 保护</li>
 * </ul>
 *
 * <p>与 {@link MenuController}（{@code /api/menu}、{@code /api/menu/all}）
 * 路径无冲突：两者共用 {@code /api/menu} 前缀但具体路径不同。
 */
@RestController
@RequestMapping("/api/menu")
@RequiredArgsConstructor
public class SysMenuController {

    private final SysMenuService sysMenuService;

    /**
     * 完整菜单树（具备菜单管理权限后可读）。
     *
     * <p>供前端侧边栏菜单渲染 + 权限管理页左侧菜单选择树使用。
     * 返回模块→菜单两级树，每个节点包含 id/name/path/sort/status/children。
     *
     * @return 模块节点列表（含子菜单）
     */
    @SaCheckPermission("menu:list")
    @GetMapping("/tree")
    public R<List<SysMenuDTO>> tree() {
        return R.ok(sysMenuService.tree());
    }

    // ---- 管理端点（需要 menu:* 权限码） ----

    /**
     * 管理端菜单树（与公开 tree 相同，但受权限保护）。
     *
     * @return 模块��点列表（含子菜单）
     */
    @SaCheckPermission("menu:list")
    @GetMapping("/admin")
    public R<List<SysMenuDTO>> adminTree() {
        return R.ok(sysMenuService.tree());
    }

    /**
     * 新增模块/菜单。
     *
     * @param request 创建请求（含节点类型校验）
     * @return 创建后的菜单节点
     */
    @SaCheckPermission("menu:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增菜单/模块", menuName = "菜单管理")
    @PostMapping("/admin")
    public R<SysMenuDTO> create(@Valid @RequestBody SysMenuCreateRequest request) {
        return R.ok(sysMenuService.create(request));
    }

    /**
     * 更新模块/菜单（部分更新）。
     *
     * @param id      菜单节点 ID
     * @param request 更新请求（仅非空字段生效）
     * @return 更新后的菜单节点
     */
    @SaCheckPermission("menu:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改菜单/模块", menuName = "菜单管理",
            beforeState = "@sysMenuServiceImpl.get(#p0).status", afterState = "#result.data.status")
    @PutMapping("/admin/{id}")
    public R<SysMenuDTO> update(
            @PathVariable Long id, @Valid @RequestBody SysMenuUpdateRequest request) {
        return R.ok(sysMenuService.update(id, request));
    }

    /**
     * 删除模块/菜单（级联删除子菜单 + 关联按钮权限，由 DB CASCADE 保证）。
     *
     * @param id 菜单节点 ID
     */
    @SaCheckPermission("menu:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除菜单/模块", menuName = "菜单管理")
    @DeleteMapping("/admin/{id}")
    public R<Void> delete(@PathVariable Long id) {
        sysMenuService.delete(id);
        return R.ok();
    }
}
