package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.HostGroupService;
import io.github.kevin.codify.web.dto.req.HostGroupCreateRequest;
import io.github.kevin.codify.web.dto.resp.HostGroupDTO;
import io.github.kevin.codify.web.dto.req.HostGroupUpdateRequest;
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
 * 主机分组 REST 控制器。
 *
 * <p>统一返回 {@link R}；列表 / 树 / 详情使用同一权限码 {@code host-group:list}（树为列表衍生），
 * 写操作分别受 {@code host-group:add/update/delete} 保护。
 */
@RestController
@RequestMapping("/api/host-groups")
@RequiredArgsConstructor
public class HostGroupController {

    private final HostGroupService groupService;

    @SaCheckPermission("host-group:list")
    @GetMapping
    public R<List<HostGroupDTO>> list() {
        return R.ok(groupService.list());
    }

    @SaCheckPermission("host-group:list")
    @GetMapping("/tree")
    public R<List<HostGroupDTO>> tree() {
        return R.ok(groupService.tree());
    }

    @SaCheckPermission("host-group:list")
    @GetMapping("/{id}")
    public R<HostGroupDTO> get(@PathVariable Long id) {
        return R.ok(groupService.get(id));
    }

    @SaCheckPermission("host-group:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增主机分组", menuName = "主机管理")
    @PostMapping
    public R<HostGroupDTO> create(@Valid @RequestBody HostGroupCreateRequest request) {
        return R.ok(groupService.create(request));
    }

    @SaCheckPermission("host-group:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改主机分组", menuName = "主机管理",
            beforeState = "@hostGroupServiceImpl.get(#p0).status", afterState = "#result.data.status")
    @PutMapping("/{id}")
    public R<HostGroupDTO> update(
            @PathVariable Long id, @Valid @RequestBody HostGroupUpdateRequest request) {
        return R.ok(groupService.update(id, request));
    }

    @SaCheckPermission("host-group:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除主机分组", menuName = "主机管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        groupService.delete(id);
        return R.ok();
    }
}
