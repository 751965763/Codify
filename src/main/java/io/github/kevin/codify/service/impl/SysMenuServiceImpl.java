package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.SysMenuConvertMapper;
import io.github.kevin.codify.entity.SysMenu;
import io.github.kevin.codify.mapper.SysMenuMapper;
import io.github.kevin.codify.service.SysMenuService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.resp.MenuNode;
import io.github.kevin.codify.web.dto.req.SysMenuCreateRequest;
import io.github.kevin.codify.web.dto.resp.SysMenuDTO;
import io.github.kevin.codify.web.dto.req.SysMenuUpdateRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 菜单管理业务服务实现（继承 {@link AbstractCrudService}，V8 新增）。
 *
 * <p>核心功能：
 * <ul>
 *   <li>{@link #tree()} 一次查全表 → 内存构建模块→菜单两级树</li>
 *   <li>{@link #create(SysMenuCreateRequest)} 校验节点类型一致性后插入（模块/菜单分支处理）</li>
 *   <li>{@link #delete(Long)} 删除节点（DB 层 CASCADE 自动级联子菜单+按钮权限，beforeDelete 为空）</li>
 * </ul>
 *
 * <p>节点约束：
 * <ul>
 *   <li>parent_id IS NULL → 模块节点（module_name + module_icon 必填）</li>
 *   <li>parent_id IS NOT NULL → 菜单节点（menu_name + menu_path 必填，parent_id 必须指向模块节点）</li>
 *   <li>仅支持两级深度：模块→菜单</li>
 * </ul>
 */
@Service
public class SysMenuServiceImpl
        extends AbstractCrudService<SysMenu, SysMenuDTO, SysMenuCreateRequest, SysMenuUpdateRequest>
        implements SysMenuService {

    private final SysMenuConvertMapper sysMenuConvertMapper;

    public SysMenuServiceImpl(SysMenuMapper mapper, SysMenuConvertMapper sysMenuConvertMapper) {
        super(mapper);
        this.sysMenuConvertMapper = sysMenuConvertMapper;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "菜单";
    }

    @Override
    protected SysMenuDTO toDTO(SysMenu menu) {
        SysMenuDTO dto = sysMenuConvertMapper.toDTO(menu);
        dto.setChildren(new ArrayList<>());
        return dto;
    }

    @Override
    protected SysMenu toCreateEntity(SysMenuCreateRequest request) {
        SysMenu entity = sysMenuConvertMapper.toEntity(request);
        if (request.getParentId() == null || request.getParentId() == 0) {
            // 模块节点
            entity.setComponent("BasicLayout");
            entity.setParentId(null);
        } else {
            // 菜单节点
            entity.setParentId(request.getParentId());
        }
        if (entity.getSort() == null) {
            entity.setSort(0);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        return entity;
    }

    @Override
    protected void applyUpdate(SysMenuUpdateRequest request, SysMenu entity) {
        sysMenuConvertMapper.applyUpdate(request, entity);
        // 更新后校验节点类型一致性（更新不支持移动节点，parentId 保持原值）
        boolean stillModule = entity.getParentId() == null || entity.getParentId() == 0;
        if (stillModule) {
            if (entity.getModuleName() == null || entity.getModuleName().isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "模块节点的 moduleName 不能为空");
            }
        } else {
            if (entity.getMenuName() == null || entity.getMenuName().isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "菜单节点的 menuName 不能为空");
            }
            if (entity.getMenuPath() == null || entity.getMenuPath().isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "菜单节点的 menuPath 不能为空");
            }
        }
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(SysMenuCreateRequest request) {
        // 节点类型一致性校验（字段必填）
        validateCreateRequest(request);
        // 菜单节点：父节点必须存在且为模块节点（仅支持两级）
        Long pid = request.getParentId();
        if (pid != null && pid != 0) {
            SysMenu parent = baseMapper.selectById(pid);
            if (parent == null) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "父节点不存在: " + pid);
            }
            if (parent.getParentId() != null && parent.getParentId() != 0) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "菜单只能挂载到模块节点下，不支持三级层级");
            }
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public List<SysMenuDTO> tree() {
        List<SysMenu> all = baseMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getParentId).orderByAsc(SysMenu::getSort));

        Map<Long, SysMenuDTO> nodeMap = new LinkedHashMap<>();
        for (SysMenu m : all) {
            nodeMap.put(m.getId(), toDTO(m));
        }

        List<SysMenuDTO> roots = new ArrayList<>();
        for (SysMenuDTO node : nodeMap.values()) {
            Long pid = node.getParentId();
            if (pid == null || pid == 0) {
                roots.add(node);
            } else {
                SysMenuDTO parent = nodeMap.get(pid);
                if (parent != null) {
                    parent.getChildren().add(node);
                } else {
                    // 孤儿节点（父节点缺失），作为根节点
                    roots.add(node);
                }
            }
        }
        return roots;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SysMenuDTO> list() {
        return toDTOList(baseMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getParentId).orderByAsc(SysMenu::getSort)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuNode> visibleTree() {
        List<SysMenuDTO> allMenus = baseMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                        .eq(SysMenu::getStatus, 1)
                        .orderByAsc(SysMenu::getParentId).orderByAsc(SysMenu::getSort))
                .stream().map(this::toDTO).toList();
        if (!StpUtil.isLogin()) {
            return List.of();
        }
        List<String> roles = StpUtil.getRoleList();
        List<SysMenuDTO> visible = roles.contains("super-admin")
                ? allMenus : filterByPermission(allMenus);
        return buildVisibleTree(visible, roles);
    }

    private List<SysMenuDTO> filterByPermission(List<SysMenuDTO> allMenus) {
        Set<Long> permittedMenuIds = StpUtil.getPermissionList().stream()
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
        Set<Long> visibleModuleIds = new HashSet<>();
        List<SysMenuDTO> visibleMenus = new java.util.ArrayList<>();
        for (SysMenuDTO menu : allMenus) {
            boolean isModule = menu.getParentId() == null || menu.getParentId() == 0;
            if (!isModule && permittedMenuIds.contains(menu.getId())) {
                visibleMenus.add(menu);
                if (menu.getParentId() != null) {
                    visibleModuleIds.add(menu.getParentId());
                }
            }
        }
        for (SysMenuDTO menu : allMenus) {
            boolean isModule = menu.getParentId() == null || menu.getParentId() == 0;
            if (isModule && visibleModuleIds.contains(menu.getId())) {
                visibleMenus.add(menu);
            }
        }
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

    private List<MenuNode> buildVisibleTree(List<SysMenuDTO> menus, List<String> roles) {
        Map<Long, MenuNode> nodeMap = new LinkedHashMap<>();
        List<MenuNode> allNodes = new ArrayList<>();
        for (SysMenuDTO menu : menus) {
            MenuNode node = toMenuNode(menu, roles);
            allNodes.add(node);
            nodeMap.put(menu.getId(), node);
        }
        List<MenuNode> roots = new ArrayList<>();
        for (MenuNode node : allNodes) {
            Long pid = node.getParentId();
            if (pid == null || pid == 0) {
                roots.add(node);
            } else {
                MenuNode parent = nodeMap.get(pid);
                if (parent == null) {
                    roots.add(node);
                } else {
                    parent.getChildren().add(node);
                }
            }
        }
        for (MenuNode root : roots) {
            if (!root.getChildren().isEmpty() && root.getChildren().get(0).getMenuPath() != null) {
                root.setRedirect(root.getChildren().get(0).getMenuPath());
            }
        }
        return roots;
    }

    private MenuNode toMenuNode(SysMenuDTO menu, List<String> roles) {
        MenuNode node = new MenuNode();
        boolean isModule = menu.getParentId() == null || menu.getParentId() == 0;
        node.setId(menu.getId());
        node.setName(displayName(menu, isModule, roles));
        node.setCode(null);
        node.setParentId(menu.getParentId());
        node.setResource(menu.getMenuPath());
        node.setModuleName(menu.getModuleName());
        node.setModuleIcon(menu.getModuleIcon());
        node.setMenuPath(menu.getMenuPath());
        node.setIsModule(isModule);
        node.setComponent(menu.getComponent());
        node.setOrder(menu.getSort());
        node.setIcon(isModule ? menu.getModuleIcon() : null);
        node.setHideInMenu(false);
        return node;
    }

    private String displayName(SysMenuDTO menu, boolean isModule, List<String> roles) {
        String name = isModule ? menu.getModuleName() : menu.getMenuName();
        if (roles == null || roles.contains("super-admin")) {
            return name;
        }
        String path = menu.getMenuPath();
        if (roles.contains("student") && !roles.contains("teacher")) {
            if (isModule && "教学管理".equals(name)) {
                return "我的课程";
            }
            if ("/courses".equals(path)) {
                return "课程列表";
            }
            if ("/help-requests".equals(path)) {
                return "我的求助";
            }
        } else if (roles.contains("teacher")) {
            if ("/courses".equals(path)) {
                return "我的教学";
            }
            if ("/help-requests".equals(path)) {
                return "学生求助";
            }
        }
        return name;
    }

    // ==================== 私有辅助方法 ====================

    /**
     * 校验创建请求的节点类型一致性。
     *
     * <ul>
     *   <li>模块节点：parentId 为空或 0，moduleName 必填</li>
     *   <li>菜单节点：parentId > 0，menuName + menuPath 必填</li>
     * </ul>
     */
    private void validateCreateRequest(SysMenuCreateRequest request) {
        Long pid = request.getParentId();
        if (pid == null || pid == 0) {
            if (request.getModuleName() == null || request.getModuleName().isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "模块节点必须填写 moduleName");
            }
        } else {
            if (request.getMenuName() == null || request.getMenuName().isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "菜单节点必须填写 menuName");
            }
            if (request.getMenuPath() == null || request.getMenuPath().isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "菜单节点必须填写 menuPath");
            }
        }
    }
}
