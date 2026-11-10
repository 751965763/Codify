package io.github.kevin.shellforge.service.impl;

import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.mapper.LearningCardMapper;
import io.github.kevin.shellforge.mapper.OrganizationMapper;
import io.github.kevin.shellforge.mapper.PracticeSessionMapper;
import io.github.kevin.shellforge.service.DashboardService;
import io.github.kevin.shellforge.service.PracticeService;
import io.github.kevin.shellforge.web.vo.DashboardStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 看板统计聚合服务实现。
 *
 * <p>聚合各 Mapper 的 {@code selectCount} 与练习排行榜前 5 名，供首页真实数据看板使用。
 * 仅登录即可访问（由 Sa-Token 拦截器保证），不附加额外权限码。
 */
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final HostMapper hostMapper;
    private final PracticeSessionMapper practiceSessionMapper;
    private final LearningCardMapper learningCardMapper;
    private final OrganizationMapper organizationMapper;
    private final PracticeService practiceService;

    @Override
    @Transactional(readOnly = true)
    public DashboardStatsVO stats() {
        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setHostTotal(hostMapper.selectCount(null));
        vo.setPracticeSessionTotal(practiceSessionMapper.selectCount(null));
        vo.setLearningCardTotal(learningCardMapper.selectCount(null));
        vo.setOrganizationTotal(organizationMapper.selectCount(null));
        vo.setRankTop(practiceService.rankList().stream().limit(5).toList());
        return vo;
    }
}
