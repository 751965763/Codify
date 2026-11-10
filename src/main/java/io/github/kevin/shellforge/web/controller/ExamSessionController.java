package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.service.ExamSessionService;
import io.github.kevin.shellforge.web.dto.ExamAnswerSaveRequest;
import io.github.kevin.shellforge.web.dto.ExamReviewRequest;
import io.github.kevin.shellforge.web.dto.ExamSessionDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生考试作答 REST 控制器（V11 新增）。
 *
 * <p>覆盖：客观题/上机题作答保存、交卷（含超时自动交卷）、教师批阅、学生成绩查看。
 * 学生作答端点仅要求登录（{@code @SaCheckLogin}），权限码 {@code exam:take} 入库备 RBAC
 * （与 LearningRecordController 同范式）；教师批阅仍要求 {@code exam:paper:review}。
 */
@RestController
@RequestMapping("/api/exam-sessions")
@RequiredArgsConstructor
public class ExamSessionController {

    private final ExamSessionService examSessionService;

    /**
     * 保存逐题作答。
     *
     * <p>客观题：{@code {selectedKeys:["A"]}}；上机题：{@code {recordId, hostIds[]}}
     * （recordId 由前端开终端前 POST /api/exam-records/start 生成）。
     */
    @SaCheckLogin
    @PutMapping("/{id}/answers/{answerId}")
    public R<Void> saveAnswer(
            @PathVariable Long id,
            @PathVariable Long answerId,
            @RequestBody ExamAnswerSaveRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (request.getSelectedKeys() != null) {
            examSessionService.saveObjectiveAnswer(id, answerId, request.getSelectedKeys(), userId);
        } else {
            examSessionService.saveHandsOnAnswer(id, answerId, request.getRecordId(),
                    request.getHostIds(), userId);
        }
        return R.ok();
    }

    /** 交卷：客观题自动判分 + 上机题建议分 + 总分重算；重复交卷幂等拒绝。 */
    @SaCheckLogin
    @PostMapping("/{id}/submit")
    public R<ExamSessionDTO> submit(@PathVariable Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examSessionService.submit(id, userId, false));
    }

    /** EXA-09 本人成绩：各题得分/评语（已批阅或考试结束后可见）。 */
    @SaCheckLogin
    @GetMapping("/{id}/result")
    public R<ExamSessionDTO> result(@PathVariable Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examSessionService.myResult(id, userId));
    }

    /**
     * 教师批阅：入参 {@code {answers:[{answerId, manualScore?, manualComment?}], reviewComment?}}；
     * 写 final_score/manual_* + score_adjust_log 留痕，全部题处理完置 review_status=DONE。
     */
    @SaCheckPermission("exam:paper:review")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "批阅考试答卷", menuName = "考试管理")
    @PostMapping("/{id}/review")
    public R<ExamSessionDTO> review(@PathVariable Long id,
                                    @Valid @RequestBody ExamReviewRequest request) {
        Long operatorId = StpUtil.getLoginIdAsLong();
        return R.ok(examSessionService.review(id, request, operatorId));
    }
}
