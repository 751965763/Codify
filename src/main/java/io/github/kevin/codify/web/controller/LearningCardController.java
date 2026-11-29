package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.LearningCardService;
import io.github.kevin.codify.web.dto.req.LearningCardCreateRequest;
import io.github.kevin.codify.web.dto.resp.LearningCardDTO;
import io.github.kevin.codify.web.dto.req.LearningCardUpdateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
 * 学习卡片控制器（模块四）。写操作受 Sa-Token 权限注解保护。
 *
 * <p>支持按知识点 / 难度 / 标签筛选；标签为模糊匹配。
 */
@Validated
@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
public class LearningCardController {

    private final LearningCardService learningCardService;

    @SaCheckPermission("card:list")
    @GetMapping
    public R<PageResult<LearningCardDTO>> list(
            @RequestParam(required = false) Long knowledgePointId,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Long chapterId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
        return R.ok(
                learningCardService.page(knowledgePointId, difficulty, tag, chapterId, current, size));
    }

    @SaCheckPermission("card:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增学习卡片", menuName = "学习卡片")
    @PostMapping
    public R<LearningCardDTO> create(@Valid @RequestBody LearningCardCreateRequest request) {
        return R.ok(learningCardService.create(request));
    }

    @SaCheckPermission("card:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改学习卡片", menuName = "学习卡片")
    @PutMapping("/{id}")
    public R<LearningCardDTO> update(
            @PathVariable Long id, @Valid @RequestBody LearningCardUpdateRequest request) {
        return R.ok(learningCardService.update(id, request));
    }

    @SaCheckPermission("card:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除学习卡片", menuName = "学习卡片")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        learningCardService.delete(id);
        return R.ok();
    }
}
