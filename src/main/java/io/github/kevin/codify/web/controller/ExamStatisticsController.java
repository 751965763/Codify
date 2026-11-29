package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.ExamStatisticsService;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.vo.ExamStatisticsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * 上机统计 REST 控制器。
 *
 * <p>与练习记录共用 {@code exam:record:list} 权限码（学生也持有）。数据范围由 Service
 * 按登录身份收敛：超管全部、教师本人组织、学生仅本人。
 */
@Validated
@RestController
@RequestMapping("/api/exam-statistics")
@RequiredArgsConstructor
public class ExamStatisticsController {

    private final ExamStatisticsService examStatisticsService;

    /** 三维度聚合统计（组织 / 章节 / 状态）。 */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/stats")
    public R<ExamStatisticsVO> stats() {
        return R.ok(examStatisticsService.stats());
    }

    /**
     * 点击统计数字下钻查看明细会话记录。
     *
     * @param dimension org / chapter / status
     * @param id        org/chapter 传数字 ID（0=未分组/未分章）；status 传英文枚举值或中文展示名
     */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/detail")
    public R<PageResult<ExamRecordDTO>> detail(
            @RequestParam String dimension,
            @RequestParam String id,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
        return R.ok(examStatisticsService.detail(dimension, id, current, size));
    }
}
