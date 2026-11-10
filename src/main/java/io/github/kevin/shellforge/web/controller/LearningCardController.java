package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.LearningCardService;
import io.github.kevin.shellforge.web.dto.LearningCardCreateRequest;
import io.github.kevin.shellforge.web.dto.LearningCardDTO;
import io.github.kevin.shellforge.web.dto.LearningCardUpdateRequest;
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

/**
 * 学习卡片控制器（模块四）。写操作受 Sa-Token 权限注解保护。
 *
 * <p>支持按知识点 / 难度 / 标签筛选；标签为模糊匹配。
 */
@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
public class LearningCardController {

    private final LearningCardService learningCardService;

    @SaCheckPermission("card:list")
    @GetMapping
    public R<IPage<LearningCardDTO>> list(
            @RequestParam(required = false) Long knowledgePointId,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Long chapterId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(
                learningCardService.page(knowledgePointId, difficulty, tag, chapterId, current, size));
    }

    @SaCheckPermission("card:add")
    @PostMapping
    public R<LearningCardDTO> create(@Valid @RequestBody LearningCardCreateRequest request) {
        return R.ok(learningCardService.create(request));
    }

    @SaCheckPermission("card:update")
    @PutMapping("/{id}")
    public R<LearningCardDTO> update(
            @PathVariable Long id, @Valid @RequestBody LearningCardUpdateRequest request) {
        return R.ok(learningCardService.update(id, request));
    }

    @SaCheckPermission("card:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        learningCardService.delete(id);
        return R.ok();
    }
}
