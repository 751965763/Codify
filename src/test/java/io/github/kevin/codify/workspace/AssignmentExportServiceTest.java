package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSnapshot;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("整作业冻结版本导出")
class AssignmentExportServiceTest {

    private final SubmissionService submissionService = mock(SubmissionService.class);
    private final SnapshotService snapshotService = mock(SnapshotService.class);
    private final AssignmentExportService service = new AssignmentExportService(
            submissionService, snapshotService, new ObjectMapper());

    @Test
    @DisplayName("先校验课程权限，再导出冻结快照和提交清单")
    void exportsFrozenSnapshotsWithManifest() throws Exception {
        when(submissionService.authorizedAssignmentCourseId(4L)).thenReturn(9L);
        when(submissionService.listForAssignment(4L)).thenReturn(List.of(row(7L, "abc123")));
        when(snapshotService.get(5L)).thenReturn(snapshot("abc123"));
        when(snapshotService.archiveSnapshotZip(5L)).thenReturn(new byte[]{1, 2, 3});

        var result = service.export(4L);

        assertThat(result.filename()).isEqualTo("assignment-4-submissions.zip");
        List<String> entries = new java.util.ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(result.content()))) {
            var entry = zip.getNextEntry();
            while (entry != null) {
                entries.add(entry.getName());
                entry = zip.getNextEntry();
            }
        }
        assertThat(entries).containsExactly("submission-7-attempt1.zip", "manifest.json");
        verify(submissionService).authorizedAssignmentCourseId(4L);
    }

    @Test
    @DisplayName("课程鉴权失败时不读取提交或快照")
    void authorizationFailureStopsExport() throws Exception {
        doThrow(new BusinessException(ApiCode.FORBIDDEN, "无权管理课程"))
                .when(submissionService).authorizedAssignmentCourseId(4L);

        assertThatThrownBy(() -> service.export(4L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("无权管理课程");
        verify(submissionService, never()).listForAssignment(4L);
        verify(snapshotService, never()).get(5L);
    }

    @Test
    @DisplayName("提交记录与冻结 commit 不一致时拒绝导出")
    void rejectsMismatchedSnapshotCommit() throws Exception {
        when(submissionService.authorizedAssignmentCourseId(4L)).thenReturn(9L);
        when(submissionService.listForAssignment(4L)).thenReturn(List.of(row(7L, "abc123")));
        when(snapshotService.get(5L)).thenReturn(snapshot("different"));

        assertThatThrownBy(() -> service.export(4L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("版本不一致");
        verify(snapshotService, never()).archiveSnapshotZip(5L);
    }

    private SubmissionService.SubmissionRow row(Long id, String commit) {
        return new SubmissionService.SubmissionRow(id, 4L, 5L, 8L, "student", "学生", 1,
                commit, "SUBMITTED", null, null, null, 1, 3L, LocalDateTime.now(), null,
                null, "SYNCED", null, LocalDateTime.now());
    }

    private CodeSnapshot snapshot(String commit) {
        CodeSnapshot snapshot = new CodeSnapshot();
        snapshot.setId(5L);
        snapshot.setWorkspaceId(3L);
        snapshot.setGitCommit(commit);
        return snapshot;
    }
}
