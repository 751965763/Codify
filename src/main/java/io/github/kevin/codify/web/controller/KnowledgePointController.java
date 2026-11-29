package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.KnowledgePointService;
import io.github.kevin.codify.web.dto.req.KnowledgePointCreateRequest;
import io.github.kevin.codify.web.dto.resp.KnowledgePointDTO;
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
 * 知识点控制器（模块四）。写操作受 Sa-Token 权限注解保护。
 */
@Validated
@RestController
@RequestMapping("/api/knowledge-points")
@RequiredArgsConstructor
public class KnowledgePointController {

    private final KnowledgePointService knowledgePointService;

    @SaCheckPermission("knowledge:list")
    @GetMapping
    public R<PageResult<KnowledgePointDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
        return R.ok(knowledgePointService.page(keyword, current, size));
    }

    @SaCheckPermission("knowledge:list")
    @GetMapping("/all")
    public R<List<KnowledgePointDTO>> all() {
        return R.ok(knowledgePointService.list());
    }

    @SaCheckPermission("knowledge:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增知识点", menuName = "知识点")
    @PostMapping
    public R<KnowledgePointDTO> create(@Valid @RequestBody KnowledgePointCreateRequest request) {
        return R.ok(knowledgePointService.create(request));
    }

    @SaCheckPermission("knowledge:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改知识点", menuName = "知识点")
    @PutMapping("/{id}")
    public R<KnowledgePointDTO> update(
            @PathVariable Long id, @Valid @RequestBody KnowledgePointCreateRequest request) {
        return R.ok(knowledgePointService.update(id, request));
    }

    @SaCheckPermission("knowledge:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除知识点", menuName = "知识点")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        knowledgePointService.delete(id);
        return R.ok();
    }
}
