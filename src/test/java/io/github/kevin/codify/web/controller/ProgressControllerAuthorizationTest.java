package io.github.kevin.codify.web.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.service.ProgressService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ProgressController 身份 fail-close")
class ProgressControllerAuthorizationTest {

    @Test
    @DisplayName("登录态缺失时拒绝查询且不调用进度服务")
    void rejectsMissingIdentity() {
        ProgressService service = mock(ProgressService.class);
        ProgressController controller = new ProgressController(service);
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);
            assertThatThrownBy(controller::progress)
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("未登录");
            verifyNoInteractions(service);
        }
    }
}
