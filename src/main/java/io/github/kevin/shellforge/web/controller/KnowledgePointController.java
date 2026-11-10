package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.KnowledgePointService;
import io.github.kevin.shellforge.web.dto.KnowledgePointCreateRequest;
import io.github.kevin.shellforge.web.dto.KnowledgePointDTO;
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
 * 知识点控制器（模块四）。写操作受 Sa-Token 权限注解保护。
 */
@RestController
@RequestMapping("/api/knowledge-points")
@RequiredArgsConstructor
public class KnowledgePointController {

    private final KnowledgePointService knowledgePointService;

    @SaCheckPermission("knowledge:list")
    @GetMapping
    public R<IPage<KnowledgePointDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(knowledgePointService.page(keyword, current, size));
    }

    @SaCheckPermission("knowledge:list")
    @GetMapping("/all")
    public R<List<KnowledgePointDTO>> all() {
        return R.ok(knowledgePointService.list());
    }

    @SaCheckPermission("knowledge:add")
    @PostMapping
    public R<KnowledgePointDTO> create(@Valid @RequestBody KnowledgePointCreateRequest request) {
        return R.ok(knowledgePointService.create(request));
    }

    @SaCheckPermission("knowledge:update")
    @PutMapping("/{id}")
    public R<KnowledgePointDTO> update(
            @PathVariable Long id, @Valid @RequestBody KnowledgePointCreateRequest request) {
        return R.ok(knowledgePointService.update(id, request));
    }

    @SaCheckPermission("knowledge:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        knowledgePointService.delete(id);
        return R.ok();
    }
}
