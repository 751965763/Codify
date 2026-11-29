package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.ExamAccessService;
import io.github.kevin.codify.service.ExamService;
import io.github.kevin.codify.service.ExamSessionService;
import io.github.kevin.codify.web.dto.resp.ExamDTO;
import io.github.kevin.codify.web.dto.req.ExamPublishRequest;
import io.github.kevin.codify.web.dto.req.ExamQuestionRefItemRequest;
import io.github.kevin.codify.web.dto.req.ExamSaveRequest;
import io.github.kevin.codify.web.dto.resp.ExamSessionDTO;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import io.github.kevin.codify.web.vo.ExamResultVO;
import io.github.kevin.codify.web.vo.ExamVO;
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
 * 上机考试（试卷）REST 控制器（V11 新增）。
 *
 * <p>教师端：试卷 CRUD、组卷、发布/撤回、成绩列表；学生端：我的考试、可选主机。
 * 导出（EXM-10）复用前端 {@code exportTable} 既有导出基础设施，成绩数据经
 * {@code GET /{id}/results} 获取，后端不再单设导出端点。
 */
@Validated
@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;
    private final ExamSessionService examSessionService;
    private final ExamAccessService examAccessService;

    // ==================== 教师端：试卷管理 ====================

    @SaCheckPermission("exam:paper:list")
    @GetMapping
    public R<PageResult<ExamDTO>> page(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
        return R.ok(examService.page(keyword, status, current, size));
    }

    @SaCheckPermission("exam:paper:list")
    @GetMapping("/{id}")
    public R<ExamDTO> get(@PathVariable Long id) {
        return R.ok(examService.getById(id));
    }

    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增考试试卷", menuName = "考试管理")
    @PostMapping
    public R<ExamDTO> create(@Valid @RequestBody ExamSaveRequest request) {
        return R.ok(examService.create(request));
    }

    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改考试试卷", menuName = "考试管理")
    @PutMapping("/{id}")
    public R<ExamDTO> update(@PathVariable Long id, @Valid @RequestBody ExamSaveRequest request) {
        return R.ok(examService.update(id, request));
    }

    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除考试试卷", menuName = "考试管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        examService.delete(id);
        return R.ok();
    }

    /**
     * 保存试卷题目（全量覆盖，生成快照并重算总分）。
     * 入参：{@code [{questionId, sortNo, score}]}。
     */
    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "保存试卷题目", menuName = "考试管理")
    @PutMapping("/{id}/questions")
    public R<ExamDTO> saveQuestions(
            @PathVariable Long id,
            @Valid @RequestBody List<@Valid ExamQuestionRefItemRequest> items) {
        return R.ok(examService.saveQuestions(id, items));
    }

    /** 发布考试：写 exam_org / exam_host，status=PUBLISHED。 */
    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "发布考试", menuName = "考试管理",
            beforeState = "@examServiceImpl.getById(#p0).status",
            afterState = "#result.data.status")
    @PostMapping("/{id}/publish")
    public R<ExamDTO> publish(@PathVariable Long id, @Valid @RequestBody ExamPublishRequest request) {
        return R.ok(examService.publish(id, request));
    }

    /** 撤回考试：PUBLISHED → WITHDRAWN。 */
    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "撤回考试", menuName = "考试管理",
            beforeState = "@examServiceImpl.getById(#p0).status",
            afterState = "#result.data.status")
    @PostMapping("/{id}/withdraw")
    public R<ExamDTO> withdraw(@PathVariable Long id) {
        return R.ok(examService.withdraw(id));
    }

    // ==================== 教师端：成绩 ====================

    /**
     * EXM-09 成绩列表：学生/组织/各题得分/总分/批阅状态/用时。
     * P1-2 数据范围：非超管仅返回本人组织学生的成绩。
     */
    @SaCheckPermission("exam:paper:list")
    @GetMapping("/{id}/results")
    public R<List<ExamResultVO>> results(@PathVariable Long id) {
        Long operatorId = StpUtil.getLoginIdAsLong();
        return R.ok(examSessionService.resultsForExam(id, operatorId));
    }

    // ==================== 学生端 ====================
    // 学生端接口统一要求 exam:take，并由 exam_org（发布时选择的目标组织）收敛可见范围。
    // 教师管理端点保留独立的 exam:paper:* 权限，学生不会被授予这些管理权限。

    /** EXA-01 我的考试：本人组织已发布考试 + 状态机 + 本人 session 摘要。 */
    @SaCheckPermission("exam:take")
    @GetMapping("/my")
    public R<List<ExamVO>> my() {
        return R.ok(examService.listForStudent());
    }

    /** EXA-03 进入考试：创建或恢复 exam_session（deadline 一次定死），返回题目列表（不含答案）。 */
    @SaCheckPermission("exam:take")
    @OperationLog(type = OperTypeEnum.OTHER, value = "进入考试", menuName = "上机考试")
    @PostMapping("/{examId}/enter")
    public R<ExamSessionDTO> enter(@PathVariable Long examId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examSessionService.enter(examId, userId));
    }

    /** EXA-04 可选主机列表（exam_host；为空则前端降级为现有自选主机列表）。 */
    @SaCheckPermission("exam:take")
    @GetMapping("/{examId}/hosts")
    public R<List<HostDTO>> examHosts(@PathVariable Long examId) {
        return R.ok(examAccessService.listExamHostDTOs(examId));
    }
}
