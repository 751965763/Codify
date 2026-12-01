package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduTeacherCourseMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.projection.WorkspacePreviewTarget;
import io.github.kevin.codify.mapper.projection.WorkspaceTemplateTarget;
import io.github.kevin.codify.service.CourseTemplateService;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.ArgumentCaptor;

class WorkspaceBackfillBatchingTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Workspace.class);
    }

    @TempDir
    Path tempDir;

    @Test
    void templateBackfillAdvancesKeysetCursorAndHandlesShortFinalBatch() {
        WorkspaceMapper mapper = mock(WorkspaceMapper.class);
        WorkspaceProperties properties = new WorkspaceProperties();
        properties.setBaseDir(tempDir.toString());
        WorkspaceTemplateBackfillService service = new WorkspaceTemplateBackfillService(mapper, properties);
        when(mapper.selectLegacyTemplateTargets(0, 100)).thenReturn(List.of(
                new WorkspaceTemplateTarget(3L, "missing", "课程", "VUE")));
        when(mapper.selectLegacyTemplateTargets(3, 100)).thenReturn(List.of(
                new WorkspaceTemplateTarget(8L, "missing-too", "课程", "VUE")));
        when(mapper.selectLegacyTemplateTargets(8, 100)).thenReturn(List.of());

        service.backfill();

        verify(mapper).selectLegacyTemplateTargets(0, 100);
        verify(mapper).selectLegacyTemplateTargets(3, 100);
        verify(mapper).selectLegacyTemplateTargets(8, 100);
    }

    @Test
    void previewBackfillReadsBoundedProjectionsAndUpdatesOnlyChangedRows() {
        WorkspaceMapper mapper = mock(WorkspaceMapper.class);
        PreviewProperties preview = new PreviewProperties();
        preview.setUrlTemplate("http://localhost:8090/preview/{namespace}/");
        WorkspacePreviewBackfillService batchService = new WorkspacePreviewBackfillService(mapper, preview);
        when(mapper.selectPreviewTargets(0, 500)).thenReturn(List.of(
                new WorkspacePreviewTarget(2L, "c1-u1", "old"),
                new WorkspacePreviewTarget(4L, "c1-u2", "http://localhost:8090/preview/c1-u2/"),
                new WorkspacePreviewTarget(6L, "", "old")));
        when(mapper.update(any(), any())).thenReturn(1);

        assertThat(batchService.backfillBatch(0)).isEqualTo(
                new WorkspacePreviewBackfillService.Result(6, 1, true));
        verify(mapper, never()).selectPreviewTargets(6, 500);
        verify(mapper, never()).selectList(any());
        verify(mapper, never()).updateById(any(Workspace.class));
        verify(mapper).update(any(), any());
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Workspace>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class);
        verify(mapper).update(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("id =");
        assertThat(captor.getValue().getSqlSet()).contains("preview_domain");
        assertThat(captor.getValue().getParamNameValuePairs().values())
                .contains(2L, "http://localhost:8090/preview/c1-u1/");
    }

    @Test
    void previewBackfillStopsAfterShortFinalBatch() {
        WorkspacePreviewBackfillService batches = mock(WorkspacePreviewBackfillService.class);
        when(batches.backfillBatch(0)).thenReturn(new WorkspacePreviewBackfillService.Result(500, 2, false));
        when(batches.backfillBatch(500)).thenReturn(new WorkspacePreviewBackfillService.Result(501, 1, true));
        WorkspaceService service = new WorkspaceService(mock(WorkspaceMapper.class), mock(EduCourseMapper.class),
                mock(EduEnrollmentMapper.class), mock(EduTeacherCourseMapper.class), new WorkspaceProperties(),
                new PreviewProperties(), mock(WorkspaceTemplateBackfillService.class), batches,
                mock(CourseTemplateService.class));

        service.backfillPreviewDomains();

        verify(batches).backfillBatch(0);
        verify(batches).backfillBatch(500);
        verifyNoMoreInteractions(batches);
    }
}
