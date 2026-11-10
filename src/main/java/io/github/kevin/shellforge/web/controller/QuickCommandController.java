package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.service.QuickCommandService;
import io.github.kevin.shellforge.web.dto.QuickCommandCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandUpdateRequest;
import jakarta.validation.Valid;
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

/** 快速命令 REST 控制器。 */
@RestController
@RequestMapping("/api/quick-commands")
@RequiredArgsConstructor
public class QuickCommandController {

    private final QuickCommandService commandService;

    @SaCheckPermission("command:list")
    @GetMapping
    public R<IPage<QuickCommandDTO>> list(
            @RequestParam(required = false) Long groupId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(commandService.page(groupId, keyword, current, size));
    }

    @SaCheckPermission("command:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增快速命令", menuName = "快速命令")
    @PostMapping
    public R<QuickCommandDTO> create(@Valid @RequestBody QuickCommandCreateRequest request) {
        return R.ok(commandService.create(request));
    }

    @SaCheckPermission("command:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改快速命令", menuName = "快速命令")
    @PutMapping("/{id}")
    public R<QuickCommandDTO> update(
            @PathVariable Long id, @Valid @RequestBody QuickCommandUpdateRequest request) {
        return R.ok(commandService.update(id, request));
    }

    @SaCheckPermission("command:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除快速命令", menuName = "快速命令")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        commandService.delete(id);
        return R.ok();
    }
}
