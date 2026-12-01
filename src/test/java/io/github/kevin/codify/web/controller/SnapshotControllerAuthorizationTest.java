package io.github.kevin.codify.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.workspace.GiteaService;
import io.github.kevin.codify.workspace.SnapshotArchiveService;
import io.github.kevin.codify.workspace.SnapshotService;
import io.github.kevin.codify.workspace.SnapshotFacadeServiceImpl;
import io.github.kevin.codify.workspace.WorkspaceService;
import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

@DisplayName("SnapshotController 快照文件访问范围")
class SnapshotControllerAuthorizationTest {

    private final SnapshotService snapshotService = mock(SnapshotService.class);
    private final WorkspaceService workspaceService = mock(WorkspaceService.class);
    private final SnapshotArchiveService archiveService = mock(SnapshotArchiveService.class);
    private final CourseService courseService = mock(CourseService.class);
    private final SnapshotFacadeServiceImpl facadeService = new SnapshotFacadeServiceImpl(
            snapshotService, workspaceService, archiveService, courseService, mock(GiteaService.class),
            mock(org.springframework.context.ApplicationEventPublisher.class));
    private final SnapshotController controller = new SnapshotController(facadeService);

    @Test
    @DisplayName("按快照所属工作区鉴权，不得把快照 ID 当工作区 ID")
    void readFileAt_authorizesSnapshotWorkspace() throws IOException {
        SnapshotDTO snapshot = new SnapshotDTO(42L, 7L, "MANUAL", null, null,
                "DONE", null, "abc", 1, 10L, null);
        WorkspaceService.WorkspaceRef workspace = new WorkspaceService.WorkspaceRef(
                7L, 100L, 9L, "c9-u100");
        when(snapshotService.getSnapshot(42L)).thenReturn(snapshot);
        when(workspaceService.getWorkspaceRefById(7L)).thenReturn(workspace);
        when(snapshotService.readFileAt(42L, "index.html")).thenReturn("<h1>ok</h1>");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(100L);
            var result = controller.readFileAt(42L, "index.html").getData();
            assertThat(result.content()).isEqualTo("<h1>ok</h1>");
        }
        verify(workspaceService, never()).getWorkspaceRefById(42L);
    }

    @Test
    @DisplayName("他人快照在读取文件内容前被拒绝")
    void readFileAt_rejectsAnotherOwnersSnapshot() throws IOException {
        SnapshotDTO snapshot = new SnapshotDTO(42L, 7L, "MANUAL", null, null,
                "DONE", null, "abc", 1, 10L, null);
        WorkspaceService.WorkspaceRef workspace = new WorkspaceService.WorkspaceRef(
                7L, 100L, 9L, "c9-u100");
        when(snapshotService.getSnapshot(42L)).thenReturn(snapshot);
        when(workspaceService.getWorkspaceRefById(7L)).thenReturn(workspace);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);
            assertThatThrownBy(() -> controller.readFileAt(42L, "index.html"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问");
        }
        verify(snapshotService, never()).readFileAt(any(), any());
    }

    @Test
    @DisplayName("他人快照在读取历史文件列表前被拒绝")
    void listFilesAt_rejectsAnotherOwnersSnapshot() throws IOException {
        SnapshotDTO snapshot = new SnapshotDTO(42L, 7L, "MANUAL", null, null,
                "DONE", null, "abc", 1, 10L, null);
        WorkspaceService.WorkspaceRef workspace = new WorkspaceService.WorkspaceRef(
                7L, 100L, 9L, "c9-u100");
        when(snapshotService.getSnapshot(42L)).thenReturn(snapshot);
        when(workspaceService.getWorkspaceRefById(7L)).thenReturn(workspace);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);
            assertThatThrownBy(() -> controller.listFilesAt(42L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问");
        }
        verify(snapshotService, never()).listFilesAt(any());
    }
}
