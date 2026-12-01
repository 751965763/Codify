package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.mapper.ExamStatisticsMapper;
import io.github.kevin.codify.mapper.projection.ExamStatisticsProjection.DetailRow;
import io.github.kevin.codify.mapper.projection.ExamStatisticsProjection.GroupRow;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.vo.ExamStatisticsVO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

@DisplayName("上机统计 SQL 投影映射与数据范围")
class ExamStatisticsServiceTest {

    private final ExamStatisticsMapper mapper = mock(ExamStatisticsMapper.class);
    private final UserService userService = mock(UserService.class);
    private final ExamStatisticsServiceImpl service = new ExamStatisticsServiceImpl(mapper, userService);

    @Test
    @DisplayName("学生统计只查询本人范围并映射 SQL 分组")
    void studentStatsUsesOwnScope() {
        when(mapper.groupByOrg("USER", null, 3L)).thenReturn(List.of(group("9", "一班", 2L)));
        when(mapper.groupByChapter("USER", null, 3L)).thenReturn(List.of(group("0", "未分章", 1L)));
        when(mapper.groupByStatus("USER", null, 3L)).thenReturn(List.of(group("SUBMITTED", "已提交", 2L)));
        when(mapper.countTotal("USER", null, 3L)).thenReturn(2L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(3L);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);

            ExamStatisticsVO result = service.stats();

            assertThat(result.getTotalSessions()).isEqualTo(2L);
            assertThat(result.getByOrg()).singleElement().satisfies(item -> {
                assertThat(item.getId()).isEqualTo("9");
                assertThat(item.getName()).isEqualTo("一班");
                assertThat(item.getCount()).isEqualTo(2L);
            });
            verifyNoInteractions(userService);
        }
    }

    @Test
    @DisplayName("教师无组织时统计与下钻均 fail-close")
    void teacherWithoutOrganizationFailsClosed() {
        when(userService.getUserDTOById(3L)).thenReturn(new UserDTO());

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(3L);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThat(service.stats().getTotalSessions()).isZero();
            assertThat(service.detail("org", "1", 1, 20).records()).isEmpty();
            verifyNoInteractions(mapper);
        }
    }

    @Test
    @DisplayName("同时绑定超管与学生角色时按全量范围统计")
    void superAdminRoleWinsOverStudentRole() {
        when(mapper.groupByOrg("ALL", null, null)).thenReturn(List.of(group("9", "一班", 5L)));
        when(mapper.groupByChapter("ALL", null, null)).thenReturn(List.of());
        when(mapper.groupByStatus("ALL", null, null)).thenReturn(List.of());
        when(mapper.countTotal("ALL", null, null)).thenReturn(5L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);

            ExamStatisticsVO result = service.stats();

            assertThat(result.getTotalSessions()).isEqualTo(5L);
            assertThat(result.getByOrg()).singleElement().satisfies(item -> {
                assertThat(item.getId()).isEqualTo("9");
                assertThat(item.getCount()).isEqualTo(5L);
            });
            verify(mapper).groupByChapter("ALL", null, null);
            verifyNoInteractions(userService);
        }
    }

    @Test
    @DisplayName("下钻在 Service 再次限制页大小并映射代码练习字段")
    void detailCapsPageSizeAndMapsCodePracticeFields() {
        DetailRow row = new DetailRow();
        row.setId(8L);
        row.setQuestionId(13L);
        row.setWorkspaceId(21L);
        row.setSnapshotId(34L);
        row.setDisplayScore(90);
        Page<DetailRow> rows = new Page<>(1, 100, 101);
        rows.setRecords(List.of(row));
        when(mapper.selectDetail(any(), eq("ALL"), eq(null), eq(null), eq("status"), eq(null),
                eq("SUBMITTED"), eq(false))).thenReturn(rows);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            var result = service.detail("status", "已提交", 0, 1000);

            assertThat(result.size()).isEqualTo(100);
            assertThat(result.current()).isEqualTo(1);
            assertThat(result.total()).isEqualTo(101);
            assertThat(result.records()).singleElement().satisfies(dto -> {
                assertThat(dto.getWorkspaceId()).isEqualTo(21L);
                assertThat(dto.getSnapshotId()).isEqualTo(34L);
                assertThat(dto.getDisplayScore()).isEqualTo(90);
            });
            ArgumentCaptor<Page<DetailRow>> page = ArgumentCaptor.forClass(Page.class);
            verify(mapper).selectDetail(page.capture(), eq("ALL"), eq(null), eq(null), eq("status"),
                    eq(null), eq("SUBMITTED"), eq(false));
            assertThat(page.getValue().getCurrent()).isEqualTo(1);
            assertThat(page.getValue().getSize()).isEqualTo(100);
        }
    }

    @Test
    @DisplayName("未登录不查询数据库，未知统计维度明确拒绝")
    void missingIdentityAndUnknownDimensionFailClosed() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);
            assertThat(service.stats().getByStatus()).isEmpty();
            verifyNoInteractions(mapper);

            assertThatThrownBy(() -> service.detail("invalid", "1", 1, 20))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("不支持的统计维度");
            verify(mapper, never()).selectDetail(any(), any(), any(), any(), any(), any(), any(), anyBoolean());
        }
    }

    private GroupRow group(String id, String name, long count) {
        GroupRow row = new GroupRow();
        row.setId(id);
        row.setName(name);
        row.setCnt(count);
        return row;
    }
}
