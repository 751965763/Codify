package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.ExamQuestionService;
import io.github.kevin.codify.web.vo.ExamChapterVO;
import io.github.kevin.codify.web.dto.req.ExamQuestionCreateRequest;
import io.github.kevin.codify.web.dto.resp.ExamPracticeQuestionDTO;
import io.github.kevin.codify.web.dto.resp.ExamQuestionDTO;
import io.github.kevin.codify.web.dto.req.ExamQuestionUpdateRequest;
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
 * 上机题目管理 REST 控制器（V5 新增）。
 *
 * <p>统一返回 {@link R}，成功码为 0；各端点受 Sa-Token 权限注解保护。
 */
@Validated
@RestController
@RequestMapping("/api/exam-questions")
@RequiredArgsConstructor
public class ExamQuestionController {

    private final ExamQuestionService examQuestionService;

    @SaCheckPermission("exam:question:list")
    @GetMapping
    public R<PageResult<ExamQuestionDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) Boolean isOnline,
            @RequestParam(required = false) Long chapterId,
            @RequestParam(required = false) String questionType,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
        return R.ok(examQuestionService.page(keyword, difficulty, isOnline, chapterId,
                questionType, current, size));
    }

    @SaCheckPermission("exam:list")
    @GetMapping("/online")
    public R<List<ExamQuestionDTO>> listOnline() {
        return R.ok(examQuestionService.listOnline());
    }

    /**
     * 按章节分组查询已上线题目（需求2：章节解锁）。
     *
     * <p>返回按章节分组的题目列表，每章含解锁状态和完成进度。
     * 供前端上机练习页按章节折叠展示 + 渐进式解锁。
     *
     * @return 章节分组列表（含解锁状态、进度、题目列表）
     */
    @SaCheckPermission("exam:list")
    @GetMapping("/chapters")
    public R<List<ExamChapterVO>> listOnlineByChapter() {
        return R.ok(examQuestionService.listOnlineByChapter());
    }

    @SaCheckPermission("exam:question:list")
    @GetMapping("/{id}")
    public R<ExamQuestionDTO> get(@PathVariable Long id) {
        return R.ok(examQuestionService.getById(id));
    }

    /**
     * V17 练习页题目内容（需 {@code exam:practice}）：不含参考答案与客观题选项，
     * 供编程工作台内的「题目内容」抽屉在练习/回看时展示任务要求。
     */
    @SaCheckPermission("exam:practice")
    @GetMapping("/{id}/practice")
    public R<ExamPracticeQuestionDTO> practiceView(@PathVariable Long id) {
        return R.ok(examQuestionService.practiceView(id));
    }

    @SaCheckPermission("exam:question:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增上机题目", menuName = "上机题目")
    @PostMapping
    public R<ExamQuestionDTO> create(@Valid @RequestBody ExamQuestionCreateRequest request) {
        return R.ok(examQuestionService.create(request));
    }

    @SaCheckPermission("exam:question:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改上机题目", menuName = "上机题目")
    @PutMapping("/{id}")
    public R<ExamQuestionDTO> update(
            @PathVariable Long id, @Valid @RequestBody ExamQuestionUpdateRequest request) {
        return R.ok(examQuestionService.update(id, request));
    }

    @SaCheckPermission("exam:question:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除上机题目", menuName = "上机题目")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        examQuestionService.delete(id);
        return R.ok();
    }

    @SaCheckPermission("exam:question:online")
    @OperationLog(type = OperTypeEnum.ONLINE, value = "上线题目", menuName = "上机题目")
    @PutMapping("/{id}/online")
    public R<Void> online(@PathVariable Long id) {
        examQuestionService.online(id);
        return R.ok();
    }

    @SaCheckPermission("exam:question:offline")
    @OperationLog(type = OperTypeEnum.OFFLINE, value = "下线题目", menuName = "上机题目")
    @PutMapping("/{id}/offline")
    public R<Void> offline(@PathVariable Long id) {
        examQuestionService.offline(id);
        return R.ok();
    }
}
