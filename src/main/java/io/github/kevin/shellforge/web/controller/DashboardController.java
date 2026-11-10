package io.github.kevin.shellforge.web.controller;

import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.DashboardService;
import io.github.kevin.shellforge.web.vo.DashboardStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 看板统计控制器。
 *
 * <p>提供首页真实数据看板统计接口 {@code GET /api/dashboard/stats}。
 * 仅要求登录（Sa-Token 拦截器已对 {@code /api/**} 做 {@code checkLogin()}），不附加额外权限码。
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public R<DashboardStatsVO> stats() {
        return R.ok(dashboardService.stats());
    }
}
