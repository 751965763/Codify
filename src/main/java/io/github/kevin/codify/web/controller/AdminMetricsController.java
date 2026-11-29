package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.AdminMetricsCounters;
import io.github.kevin.codify.service.AdminMetricsService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台指标（Sprint 6，FR-09-01 / SRS GET /api/v1/admin/metrics）。
 * 仅 super-admin 可访问；预览计数在服务层聚合。
 */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminMetricsController {

    private final AdminMetricsService adminMetricsService;

    /** 兼容 PreviewController 的进程内埋点入口。 */
    public static void incPreviewRequest() {
        AdminMetricsCounters.incrementPreviewRequest();
    }

    public static void incPreviewError() {
        AdminMetricsCounters.incrementPreviewError();
    }

    @SaCheckRole("super-admin")
    @GetMapping("/metrics")
    public R<Map<String, Object>> metrics() {
        return R.ok(adminMetricsService.metrics());
    }
}
