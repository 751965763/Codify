package io.github.kevin.codify.web.controller;

import io.github.kevin.codify.service.DashboardService;
import io.github.kevin.codify.web.vo.DashboardStatsVO;
import io.github.kevin.codify.web.vo.RankVO;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 看板统计控制器测试（standalone MockMvc，无需 Sa-Token 拦截器）。
 *
 * <p>{@code DashboardController} 需个人看板权限 {@code self:dashboard:view}（由 Sa-Token 拦截器保证），
 * 本测试不装配鉴权拦截器，直接 standaloneSetup 控制器并 mock {@link DashboardService}，验证
 * {@code GET /api/dashboard/stats} 返回正确的 {@link DashboardStatsVO} JSON。
 */
@DisplayName("DashboardController：GET /api/dashboard/stats 返回正确 VO")
@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    @Mock
    private DashboardService dashboardService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        DashboardController controller = new DashboardController(dashboardService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("GET /api/dashboard/stats 返回聚合统计 JSON")
    void stats_returnsCorrectVO() throws Exception {
        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setHostTotal(10L);
        vo.setPracticeSessionTotal(20L);
        vo.setLearningCardTotal(5L);
        vo.setOrganizationTotal(3L);
        RankVO r = new RankVO();
        r.setUserId(1L);
        r.setUsername("alice");
        r.setSessionCount(9L);
        r.setTotalScore(100L);
        r.setRank(1);
        vo.setRankTop(List.of(r));
        when(dashboardService.stats()).thenReturn(vo);

        mockMvc.perform(get("/api/dashboard/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.hostTotal").value(10))
                .andExpect(jsonPath("$.data.practiceSessionTotal").value(20))
                .andExpect(jsonPath("$.data.learningCardTotal").value(5))
                .andExpect(jsonPath("$.data.organizationTotal").value(3))
                .andExpect(jsonPath("$.data.rankTop[0].username").value("alice"))
                .andExpect(jsonPath("$.data.rankTop.length()").value(1));
    }
}
