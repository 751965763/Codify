package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.HostService;
import io.github.kevin.codify.web.dto.req.HostCreateRequest;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import io.github.kevin.codify.web.dto.req.HostUpdateRequest;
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
 * 主机管理 REST 控制器。
 *
 * <p>统一返回 {@link R}，成功码为 0；各写操作受 Sa-Token 权限注解保护。
 */
@RestController
@RequestMapping("/api/hosts")
@RequiredArgsConstructor
public class HostController {

    private final HostService hostService;

    @SaCheckPermission("host:list")
    @GetMapping
    public R<List<HostDTO>> list(@RequestParam(required = false) Long groupId) {
        return R.ok(hostService.list(groupId));
    }

    @SaCheckPermission("host:list")
    @GetMapping("/{id}")
    public R<HostDTO> get(@PathVariable Long id) {
        return R.ok(hostService.get(id));
    }

    @SaCheckPermission("host:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增主机", menuName = "主机管理")
    @PostMapping
    public R<HostDTO> create(@Valid @RequestBody HostCreateRequest request) {
        return R.ok(hostService.create(request));
    }

    @SaCheckPermission("host:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改主机", menuName = "主机管理",
            beforeState = "@hostServiceImpl.get(#p0).enabled", afterState = "#result.data.enabled")
    @PutMapping("/{id}")
    public R<HostDTO> update(@PathVariable Long id, @Valid @RequestBody HostUpdateRequest request) {
        return R.ok(hostService.update(id, request));
    }

    @SaCheckPermission("host:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除主机", menuName = "主机管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        hostService.delete(id);
        return R.ok();
    }
}
