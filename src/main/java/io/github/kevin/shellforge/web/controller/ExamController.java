package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.converter.HostConvertMapper;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.service.ExamAccessService;
import io.github.kevin.shellforge.service.ExamService;
import io.github.kevin.shellforge.service.ExamSessionService;
import io.github.kevin.shellforge.web.dto.ExamDTO;
import io.github.kevin.shellforge.web.dto.ExamPublishRequest;
import io.github.kevin.shellforge.web.dto.ExamQuestionRefItemRequest;
import io.github.kevin.shellforge.web.dto.ExamSaveRequest;
import io.github.kevin.shellforge.web.dto.ExamSessionDTO;
import io.github.kevin.shellforge.web.dto.HostDTO;
import io.github.kevin.shellforge.web.vo.ExamResultVO;
import io.github.kevin.shellforge.web.vo.ExamVO;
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
 * 上机考试（试卷）REST 控制器（V11 新增）。
 *
 * <p>教师端：试卷 CRUD、组卷、发布/撤回、成绩列表；学生端：我的考试、可选主机。
 * 导出（EXM-10）复用前端 {@code exportTable} 既有导出基础设施，成绩数据经
 * {@code GET /{id}/results} 获取，后端不再单设导出端点。
 */
@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;
    private final ExamSessionService examSessionService;
    private final ExamAccessService examAccessService;
    private final HostConvertMapper hostConvertMapper;

    // ==================== 教师端：试卷管理 ====================

    @SaCheckPermission("exam:paper:list")
    @GetMapping
    public R<IPage<ExamDTO>> page(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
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
    @OperationLog(type = OperTypeEnum.UPDATE, value = "发布考试", menuName = "考试管理")
    @PostMapping("/{id}/publish")
    public R<ExamDTO> publish(@PathVariable Long id, @RequestBody ExamPublishRequest request) {
        return R.ok(examService.publish(id, request));
    }

    /** 撤回考试：PUBLISHED → WITHDRAWN。 */
    @SaCheckPermission("exam:paper:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "撤回考试", menuName = "考试管理")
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
    // 学生端接口仅要求登录（@SaCheckLogin）：菜单可见性由 menu:<id> 权限码控制，
    // 业务权限码 exam:take 仅入库备 RBAC，不再作为接口硬门槛（与 LearningRecordController 同范式），
    // 避免角色只分配了上机考试菜单却因缺少业务权限码而 403。
    // 考试可见范围仍由 exam_org（发布时选择的目标组织）收敛，未授权学生看不到别人的考试。

    /** EXA-01 我的考试：本人组织已发布考试 + 状态机 + 本人 session 摘要。 */
    @SaCheckLogin
    @GetMapping("/my")
    public R<List<ExamVO>> my() {
        return R.ok(examService.listForStudent());
    }

    /** EXA-03 进入考试：创建或恢复 exam_session（deadline 一次定死），返回题目列表（不含答案）。 */
    @SaCheckLogin
    @OperationLog(type = OperTypeEnum.OTHER, value = "进入考试", menuName = "上机考试")
    @PostMapping("/{examId}/enter")
    public R<ExamSessionDTO> enter(@PathVariable Long examId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examSessionService.enter(examId, userId));
    }

    /** EXA-04 可选主机列表（exam_host；为空则前端降级为现有自选主机列表）。 */
    @SaCheckLogin
    @GetMapping("/{examId}/hosts")
    public R<List<HostDTO>> examHosts(@PathVariable Long examId) {
        List<Host> hosts = examAccessService.listExamHosts(examId);
        return R.ok(hosts.stream().map(hostConvertMapper::toDTO).toList());
    }
}
