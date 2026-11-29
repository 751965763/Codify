package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.QuickCommandGroupService;
import io.github.kevin.codify.web.dto.req.QuickCommandGroupCreateRequest;
import io.github.kevin.codify.web.dto.resp.QuickCommandGroupDTO;
import io.github.kevin.codify.web.dto.req.QuickCommandGroupUpdateRequest;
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

/** 快速命令分组 REST 控制器。 */
@RestController
@RequestMapping("/api/quick-command-groups")
@RequiredArgsConstructor
public class QuickCommandGroupController {

    private final QuickCommandGroupService groupService;

    @SaCheckPermission("command:group:list")
    @GetMapping
    public R<List<QuickCommandGroupDTO>> list() {
        return R.ok(groupService.list());
    }

    @SaCheckPermission("command:group:list")
    @GetMapping("/{id}")
    public R<QuickCommandGroupDTO> get(@PathVariable Long id) {
        return R.ok(groupService.get(id));
    }

    @SaCheckPermission("command:group:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增快速命令分组", menuName = "命令分组")
    @PostMapping
    public R<QuickCommandGroupDTO> create(@Valid @RequestBody QuickCommandGroupCreateRequest request) {
        return R.ok(groupService.create(request));
    }

    @SaCheckPermission("command:group:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改快速命令分组", menuName = "命令分组",
            beforeState = "@quickCommandGroupServiceImpl.get(#p0).status", afterState = "#result.data.status")
    @PutMapping("/{id}")
    public R<QuickCommandGroupDTO> update(
            @PathVariable Long id, @Valid @RequestBody QuickCommandGroupUpdateRequest request) {
        return R.ok(groupService.update(id, request));
    }

    @SaCheckPermission("command:group:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除快速命令分组", menuName = "命令分组")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        groupService.delete(id);
        return R.ok();
    }
}
