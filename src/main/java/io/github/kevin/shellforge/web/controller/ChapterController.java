package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.ChapterService;
import io.github.kevin.shellforge.web.dto.ChapterCreateRequest;
import io.github.kevin.shellforge.web.dto.ChapterDTO;
import io.github.kevin.shellforge.web.dto.ChapterUpdateRequest;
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
 * 学习章节 REST 控制器。
 *
 * <p>统一返回 {@link R}；列表按 sort 升序（即解锁/展示顺序）；写操作分别受
 * {@code chapter:add/update/delete} 保护，列表受 {@code chapter:list} 保护。
 */
@RestController
@RequestMapping("/api/chapters")
@RequiredArgsConstructor
public class ChapterController {

    private final ChapterService chapterService;

    @SaCheckPermission("chapter:list")
    @GetMapping
    public R<List<ChapterDTO>> list() {
        return R.ok(chapterService.list());
    }

    @SaCheckPermission("chapter:add")
    @PostMapping
    public R<ChapterDTO> create(@Valid @RequestBody ChapterCreateRequest request) {
        return R.ok(chapterService.create(request));
    }

    @SaCheckPermission("chapter:update")
    @PutMapping("/{id}")
    public R<ChapterDTO> update(
            @PathVariable Long id, @Valid @RequestBody ChapterUpdateRequest request) {
        return R.ok(chapterService.update(id, request));
    }

    @SaCheckPermission("chapter:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        chapterService.delete(id);
        return R.ok();
    }
}
