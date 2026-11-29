package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.entity.ShareLink;
import io.github.kevin.codify.entity.SysOperationLog;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.SysOperationLogMapper;
import io.github.kevin.codify.service.CourseService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("HelpRequestService 分享链接撤销授权")
class HelpRequestAuthorizationTest {

    @Mock private ShareLinkMapper shareLinkMapper;
    @Mock private HelpRequestMapper helpRequestMapper;
    @Mock private CourseService courseService;
    @Mock private SysOperationLogMapper operationLogMapper;
    @InjectMocks private HelpRequestService service;

    @Test
    @DisplayName("非任课教师不能撤销其他课程学生的分享链接")
    void revoke_rejectsTeacherOutsideCourse() {
        ShareLink link = new ShareLink();
        link.setId(3L);
        link.setHelpRequestId(1L);
        link.setShortCode("abcd2345");
        HelpRequest hr = new HelpRequest();
        hr.setId(1L);
        hr.setStudentId(100L);
        hr.setCourseId(9L);
        when(shareLinkMapper.selectById(3L)).thenReturn(link);
        when(helpRequestMapper.selectById(1L)).thenReturn(hr);
        doThrow(new BusinessException(403, "无权管理课程")).when(courseService).assertCourseManageable(9L);

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);
            assertThatThrownBy(() -> service.revoke(3L, 200L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权撤销");
        }
        verify(shareLinkMapper, never()).updateById(any(ShareLink.class));
        verify(operationLogMapper, never()).insert(any(SysOperationLog.class));
    }
}
