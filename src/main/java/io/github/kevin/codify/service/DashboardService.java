package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.resp.DashboardVO;
import io.github.kevin.codify.web.vo.DashboardStatsVO;

/**
 * 看板统计聚合服务接口。
 */
public interface DashboardService {

    /** 聚合首页看板所需的各项统计指标。 */
    DashboardStatsVO stats();

    /** Role-aware workspace dashboard for the current login. */
    DashboardVO dashboard();
}
