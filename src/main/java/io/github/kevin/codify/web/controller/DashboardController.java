package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.DashboardService;
import io.github.kevin.codify.web.dto.resp.DashboardVO;
import io.github.kevin.codify.web.vo.DashboardStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 角色感知看板与遗留统计入口。 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /** 框架遗留看板（旧页面数据源，前端重构后弃用）。 */
    @SaCheckPermission("self:dashboard:view")
    @GetMapping("/dashboard/stats")
    public R<DashboardStatsVO> stats() {
        return R.ok(dashboardService.stats());
    }

    @SaCheckPermission("self:dashboard:view")
    @GetMapping("/v1/dashboard")
    public R<DashboardVO> dashboard() {
        return R.ok(dashboardService.dashboard());
    }
}
