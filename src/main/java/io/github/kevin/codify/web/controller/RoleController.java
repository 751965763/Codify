package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.RoleService;
import io.github.kevin.codify.web.dto.req.AssignPermissionRequest;
import io.github.kevin.codify.web.dto.req.RoleCreateRequest;
import io.github.kevin.codify.web.dto.resp.RoleDTO;
import io.github.kevin.codify.web.dto.req.RoleUpdateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * 角色控制器（RBAC）。写操作受 Sa-Token 权限注解保护。
 */
@Validated
@RestController
@RequestMapping("/api/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @SaCheckPermission("role:list")
    @GetMapping
    public R<PageResult<RoleDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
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
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改角色", menuName = "角色管理",
            beforeState = "@roleServiceImpl.get(#p0).status", afterState = "#result.data.status")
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
