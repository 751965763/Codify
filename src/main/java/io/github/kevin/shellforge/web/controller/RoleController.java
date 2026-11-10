package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.service.RoleService;
import io.github.kevin.shellforge.web.dto.AssignPermissionRequest;
import io.github.kevin.shellforge.web.dto.RoleCreateRequest;
import io.github.kevin.shellforge.web.dto.RoleDTO;
import io.github.kevin.shellforge.web.dto.RoleUpdateRequest;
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
 * 角色控制器（RBAC）。写操作受 Sa-Token 权限注解保护。
 */
@RestController
@RequestMapping("/api/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @SaCheckPermission("role:list")
    @GetMapping
    public R<IPage<RoleDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(roleService.page(keyword, current, size));
    }

    @SaCheckPermission("role:list")
    @GetMapping("/all")
    public R<List<RoleDTO>> all() {
        return R.ok(roleService.list());
    }

    @SaCheckPermission("role:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增角色", menuName = "角色管理")
    @PostMapping
    public R<RoleDTO> create(@Valid @RequestBody RoleCreateRequest request) {
        return R.ok(roleService.create(request));
    }

    @SaCheckPermission("role:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改角色", menuName = "角色管理")
    @PutMapping("/{id}")
    public R<RoleDTO> update(@PathVariable Long id, @Valid @RequestBody RoleUpdateRequest request) {
        return R.ok(roleService.update(id, request));
    }

    @SaCheckPermission("role:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除角色", menuName = "角色管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return R.ok();
    }

    @SaCheckPermission("role:assign")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "分配角色权限", menuName = "角色管理")
    @PostMapping("/{id}/permissions")
    public R<Void> assignPermissions(
            @PathVariable Long id, @Valid @RequestBody AssignPermissionRequest request) {
        roleService.assignPermissions(id, request.getPermissionIds());
        return R.ok();
    }
}
