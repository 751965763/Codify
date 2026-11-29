package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareCommentMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.CourseDTO;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class HelpRequestFacadeServiceTest {

    private final HelpRequestMapper helpRequestMapper = mock(HelpRequestMapper.class);
    private final CourseService courseService = mock(CourseService.class);
    private final HelpRequestFacadeService facade = new HelpRequestFacadeServiceImpl(
            mock(HelpRequestService.class), mock(ShareAccessService.class), helpRequestMapper,
            mock(ShareCommentMapper.class), mock(ShareLinkMapper.class), courseService, mock(UserMapper.class));

    @Test
    void studentListAlwaysUsesOwnIdentity() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(false);

            assertThat(facade.list(9L, "OPEN")).isEmpty();

            verify(helpRequestMapper).listVisible("STUDENT", List.of(), 7L, 9L, "OPEN", 200);
        }
    }

    @Test
    void teacherListUsesOnlyVisibleActiveCourses() {
        CourseDTO course = new CourseDTO();
        course.setId(9L);
        course.setStatus(1);
        when(courseService.listVisibleCourses()).thenReturn(List.of(course));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);

            assertThat(facade.list(null, null)).isEmpty();

            verify(helpRequestMapper).listVisible("COURSE", List.of(9L), 8L, null, null, 200);
        }
    }

    @Test
    void teacherWithoutCoursesFailsClosedBeforeQuery() {
        when(courseService.listVisibleCourses()).thenReturn(List.of());
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);

            assertThat(facade.list(null, null)).isEmpty();

            verify(helpRequestMapper, never()).listVisible(any(), any(), any(), any(), any(), anyInt());
        }
    }

    @Test
    void stateSnapshotReadUsesTheSameDataScopeAsDetail() {
        HelpRequest request = new HelpRequest();
        request.setId(1L);
        request.setStudentId(7L);
        request.setCourseId(9L);
        request.setStatus("OPEN");
        when(helpRequestMapper.selectById(1L)).thenReturn(request);
        doThrow(new BusinessException(403, "无权管理课程"))
                .when(courseService).assertCourseManageable(9L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(8L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThatThrownBy(() -> facade.get(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问");
        }
    }

    @Test
    void superAdminListUsesExplicitAllScope() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            assertThat(facade.list(null, null)).isEmpty();

            verify(helpRequestMapper).listVisible("ALL", List.of(), 1L, null, null, 200);
        }
    }
}
