package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.entity.SysMenu;
import io.github.kevin.shellforge.mapper.SysMenuMapper;
import io.github.kevin.shellforge.web.dto.MenuNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 菜单控制器（V1.2 适配 backend 动态路由模式）。
 *
 * <p>V1.2 变更：
 * <ul>
 *   <li>{@code GET /api/menu/all} 按当前用户 MENU 权限过滤菜单节点</li>
 *   <li>MenuNode 填充 component/redirect/order/icon 字段，支撑前端动态路由生成</li>
 *   <li>super-admin 角色返回全量菜单（全权限）</li>
 * </ul>
 *
 * <p>端点：
 * <ul>
 *   <li>{@code GET /api/menu/all} — 当前用户可见的菜单树（供前端 Layout 侧边栏 + 动态路由）</li>
 *   <li>{@code GET /api/menu} — 兼容端点，与 /all 返回相同数据</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/menu")
@RequiredArgsConstructor
public class MenuController {

    private final SysMenuMapper sysMenuMapper;

    /**
     * 当前用户可见的菜单树：供前端 Layout 侧边栏渲染 + 动态路由生成。
     *
     * <p>V1.2：按用户 MENU 权限过滤。super-admin 返回全量；普通用户仅返回有
     * {@code menu:<id>} 权限码的菜单节点 + 其所属模块节点。
     *
     * @return 模块节点列表（每模块下挂载可见子菜单）
     */
    @GetMapping("/all")
    public R<List<MenuNode>> all() {
        List<SysMenu> allMenus = sysMenuMapper.selectList(
                new QueryWrapper<SysMenu>().eq("status", 1)
                        .orderByAsc("parent_id").orderByAsc("sort"));

        // 权限过滤
        List<SysMenu> filtered = filterByPermission(allMenus);
        return R.ok(buildTree(filtered));
    }

    /** 兼容端点：{@code GET /api/menu} 返回同一菜单树。 */
    @GetMapping
    public R<List<MenuNode>> index() {
        return all();
    }

    /**
     * 按当前用户 MENU 权限过滤菜单节点。
     *
     * <p>super-admin 返回全量；普通用户仅保留有 {@code menu:<id>} 权限码的菜单节点，
     * 以及至少有一个可见子菜单的模块节点。
     */
    private List<SysMenu> filterByPermission(List<SysMenu> allMenus) {
        // 未登录返回空列表
        if (!StpUtil.isLogin()) {
            return List.of();
        }

        // super-admin 返回全量
        List<String> roles = StpUtil.getRoleList();
        if (roles.contains("super-admin")) {
            return allMenus;
        }

        // 普通用户：从权限码中提取可见 menu_id 集合
        List<String> permissions = StpUtil.getPermissionList();
        Set<Long> permittedMenuIds = permissions.stream()
                .filter(code -> code != null && code.startsWith("menu:"))
                .map(code -> {
                    try {
                        return Long.valueOf(code.substring(5));
                    } catch (NumberFormatException e) {
                        return null;
                    }
                })
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        if (permittedMenuIds.isEmpty()) {
            return List.of();
        }

        // 过滤菜单节点：保留有权限的菜单 + 其父模块节点
        Set<Long> visibleModuleIds = new HashSet<>();
        List<SysMenu> visibleMenus = new ArrayList<>();
        for (SysMenu menu : allMenus) {
            boolean isModule = menu.getParentId() == null || menu.getParentId() == 0;
            if (!isModule) {
                // 菜单节点：仅有权限的保留
                if (permittedMenuIds.contains(menu.getId())) {
                    visibleMenus.add(menu);
                    if (menu.getParentId() != null) {
                        visibleModuleIds.add(menu.getParentId());
                    }
                }
            }
        }
        // 添加有可见子菜单的模块节点
        for (SysMenu menu : allMenus) {
            boolean isModule = menu.getParentId() == null || menu.getParentId() == 0;
            if (isModule && visibleModuleIds.contains(menu.getId())) {
                visibleMenus.add(menu);
            }
        }

        // 重新按 parent_id + sort 排序
        visibleMenus.sort((a, b) -> {
            long pa = a.getParentId() == null ? 0 : a.getParentId();
            long pb = b.getParentId() == null ? 0 : b.getParentId();
            if (pa != pb) {
                return Long.compare(pa, pb);
            }
            int sa = a.getSort() == null ? 0 : a.getSort();
            int sb = b.getSort() == null ? 0 : b.getSort();
            return Integer.compare(sa, sb);
        });

        return visibleMenus;
    }

    /**
     * 从 sys_menu 列表构建模块→菜单两级树。
     */
    private List<MenuNode> buildTree(List<SysMenu> menus) {
        Map<Long, MenuNode> nodeMap = new LinkedHashMap<>();
        List<MenuNode> allNodes = new ArrayList<>();

        for (SysMenu m : menus) {
            MenuNode node = toMenuNode(m);
            allNodes.add(node);
            nodeMap.put(m.getId(), node);
        }

        List<MenuNode> roots = new ArrayList<>();
        for (MenuNode node : allNodes) {
            Long pid = node.getParentId();
            if (pid == null || pid == 0) {
                roots.add(node);
            } else {
                MenuNode parent = nodeMap.get(pid);
                if (parent != null) {
                    parent.getChildren().add(node);
                } else {
                    roots.add(node);
                }
            }
        }

        // 为模块节点设置 redirect 到第一个子菜单
        for (MenuNode root : roots) {
            if (root.getChildren() != null && !root.getChildren().isEmpty()) {
                MenuNode firstChild = root.getChildren().get(0);
                if (firstChild.getMenuPath() != null) {
                    root.setRedirect(firstChild.getMenuPath());
                }
            }
        }

        return roots;
    }

    /**
     * SysMenu Entity → MenuNode DTO。
     *
     * <p>V1.2 适配：填充 component/redirect/order/icon/hideInMenu 字段，
     * 兼容 Vben backend 模式 RouteRecordStringComponent 格式。
     */
    private MenuNode toMenuNode(SysMenu entity) {
        MenuNode node = new MenuNode();
        boolean isModule = entity.getParentId() == null || entity.getParentId() == 0;

        node.setId(entity.getId());
        node.setName(isModule ? entity.getModuleName() : entity.getMenuName());
        node.setCode(null);
        node.setParentId(entity.getParentId());
        node.setResource(entity.getMenuPath());
        node.setModuleName(entity.getModuleName());
        node.setModuleIcon(entity.getModuleIcon());
        node.setMenuPath(entity.getMenuPath());
        node.setIsModule(isModule);

        // V1.2 新增字段
        node.setComponent(entity.getComponent());
        node.setOrder(entity.getSort());
        node.setIcon(isModule ? entity.getModuleIcon() : null);
        node.setHideInMenu(false);

        return node;
    }
}
