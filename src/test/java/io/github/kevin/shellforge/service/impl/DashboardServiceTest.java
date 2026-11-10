package io.github.kevin.shellforge.service.impl;

import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.mapper.LearningCardMapper;
import io.github.kevin.shellforge.mapper.OrganizationMapper;
import io.github.kevin.shellforge.mapper.PracticeSessionMapper;
import io.github.kevin.shellforge.service.PracticeService;
import io.github.kevin.shellforge.web.vo.DashboardStatsVO;
import io.github.kevin.shellforge.web.vo.RankVO;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/**
 * 看板统计聚合服务单元测试（mock 各 Mapper + PracticeService，不依赖数据库）。
 *
 * <p>验证 {@code stats()} 正确聚合：各 count 取自对应 Mapper 的 {@code selectCount(null)}，
 * {@code organizationTotal} 取 organization 表计数，{@code rankTop} 截断为排行榜前 5 名。
 */
@DisplayName("DashboardService：首页统计聚合单元测试")
@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private HostMapper hostMapper;

    @Mock
    private PracticeSessionMapper practiceSessionMapper;

    @Mock
    private LearningCardMapper learningCardMapper;

    @Mock
    private OrganizationMapper organizationMapper;

    @Mock
    private PracticeService practiceService;

    private DashboardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DashboardServiceImpl(
                hostMapper, practiceSessionMapper, learningCardMapper, organizationMapper, practiceService);
    }

    private List<RankVO> sevenRanks() {
        List<RankVO> list = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            RankVO r = new RankVO();
            r.setUserId((long) i);
            r.setUsername("u" + i);
            r.setSessionCount((long) i);
            r.setTotalScore((long) (i * 10));
            r.setRank(i);
            list.add(r);
        }
        return list;
    }

    @Test
    @DisplayName("stats：各 count 取 selectCount，rankTop 截断为前 5")
    void stats_aggregatesCountsAndTruncatesRank() {
        when(hostMapper.selectCount(null)).thenReturn(10L);
        when(practiceSessionMapper.selectCount(null)).thenReturn(20L);
        when(learningCardMapper.selectCount(null)).thenReturn(5L);
        when(organizationMapper.selectCount(null)).thenReturn(3L);
        when(practiceService.rankList()).thenReturn(sevenRanks());

        DashboardStatsVO vo = service.stats();
        assertEquals(10L, vo.getHostTotal());
        assertEquals(20L, vo.getPracticeSessionTotal());
        assertEquals(5L, vo.getLearningCardTotal());
        assertEquals(3L, vo.getOrganizationTotal());
        assertEquals(5, vo.getRankTop().size());
        assertEquals("u1", vo.getRankTop().get(0).getUsername());
    }
}
