package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.vo.DashboardStatsVO;

/**
 * 看板统计聚合服务接口。
 */
public interface DashboardService {

    /** 聚合首页看板所需的各项统计指标。 */
    DashboardStatsVO stats();
}
