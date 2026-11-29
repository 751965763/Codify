package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.AiGradeService;
import io.github.kevin.codify.service.ExamGradeService;
import io.github.kevin.codify.web.dto.req.AiGradeRequest;
import io.github.kevin.codify.web.dto.resp.AiGradeResultDTO;
import io.github.kevin.codify.web.dto.req.GradeRequest;
import io.github.kevin.codify.web.dto.resp.GradeResultDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 自动评分 REST 控制器（V5 新增，V7 扩展 AI 评分端点）。
 */
@RestController
@RequestMapping("/api/exam-grade")
@RequiredArgsConstructor
public class GradeController {

    private final ExamGradeService examGradeService;
    private final AiGradeService aiGradeService;

    /** 提交原有评分（命令序列比对） */
    @SaCheckPermission("exam:grade")
    @OperationLog(type = OperTypeEnum.OTHER, value = "提交评分", menuName = "上机评分")
    @PostMapping("/submit")
    public R<GradeResultDTO> submit(@Valid @RequestBody GradeRequest request) {
        return R.ok(examGradeService.grade(request));
    }

    /** V7 新增：提交 AI 评分 */
    @SaCheckPermission("ai:grade")
    @OperationLog(type = OperTypeEnum.OTHER, value = "AI评分", menuName = "上机评分")
    @PostMapping("/ai")
    public R<AiGradeResultDTO> submitAI(@Valid @RequestBody AiGradeRequest request) {
        return R.ok(aiGradeService.gradeByAI(
                request != null ? request.getExamRecordId() : null));
    }
}
