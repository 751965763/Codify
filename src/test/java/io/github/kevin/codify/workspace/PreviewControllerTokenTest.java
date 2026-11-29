package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;

@DisplayName("PreviewController 预览令牌")
class PreviewControllerTokenTest {

    private final SnapshotService snapshotService = mock(SnapshotService.class);
    private final HelpRequestFacadeService helpRequestFacadeService = mock(HelpRequestFacadeService.class);

    @Test
    @DisplayName("未配置签名密钥时拒绝签发，不使用硬编码回退密钥")
    void signHelpToken_withoutSecretFailsClosed() {
        PreviewController controller = controller(new MockEnvironment());

        assertThatThrownBy(() -> controller.signHelpToken(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt-secret");
    }

    @Test
    @DisplayName("格式错误的帮助预览令牌返回 403 且不读取归档")
    void serveHelp_malformedTokenForbidden() throws Exception {
        PreviewController controller = controller(new MockEnvironment()
                .withProperty("sa-token.jwt-secret", "test-only-secret-at-least-32-characters"));

        assertThat(controller.serveHelp(1L, "not-a-token", null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(helpRequestFacadeService);
    }

    private PreviewController controller(MockEnvironment environment) {
        return new PreviewController(mock(WorkspaceService.class), snapshotService,
                helpRequestFacadeService, environment);
    }
}
