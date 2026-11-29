package io.github.kevin.codify.web.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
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
import io.github.kevin.codify.workspace.HelpRequestService;
import io.github.kevin.codify.workspace.HelpRequestFacadeServiceImpl;
import io.github.kevin.codify.workspace.ShareAccessService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

@DisplayName("HelpRequestController 分享链接授权")
class HelpRequestControllerAuthorizationTest {

    private final HelpRequestService helpRequestService = mock(HelpRequestService.class);
    private final ShareAccessService shareAccessService = mock(ShareAccessService.class);
    private final HelpRequestMapper helpRequestMapper = mock(HelpRequestMapper.class);
    private final ShareLinkMapper shareLinkMapper = mock(ShareLinkMapper.class);
    private final CourseService courseService = mock(CourseService.class);
    private final HelpRequestFacadeServiceImpl facadeService = new HelpRequestFacadeServiceImpl(
            helpRequestService, shareAccessService, helpRequestMapper, mock(ShareCommentMapper.class),
            shareLinkMapper, courseService, mock(UserMapper.class));
    private final HelpRequestController controller = new HelpRequestController(facadeService);

    @Test
    @DisplayName("已存在短码时仍须校验工单数据范围")
    void shareUrl_rejectsNonTeachingUserBeforeReadingLinks() {
        HelpRequest hr = helpRequest();
        when(helpRequestMapper.selectById(1L)).thenReturn(hr);
        org.mockito.Mockito.doThrow(new BusinessException(403, "无权管理课程"))
                .when(courseService).assertCourseManageable(9L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);
            assertThatThrownBy(() -> controller.shareUrl(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问");
        }
        verify(shareLinkMapper, never()).selectList(any());
        org.mockito.Mockito.verifyNoInteractions(helpRequestService);
    }

    private HelpRequest helpRequest() {
        HelpRequest hr = new HelpRequest();
        hr.setId(1L);
        hr.setStudentId(100L);
        hr.setCourseId(9L);
        return hr;
    }
}
