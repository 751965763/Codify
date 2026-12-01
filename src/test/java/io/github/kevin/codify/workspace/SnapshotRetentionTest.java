package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class SnapshotRetentionTest {

    @Test
    void prunesOneBoundedBatchAtATimeAndPreservesNewestEntries() {
        CodeSnapshotMapper mapper = mock(CodeSnapshotMapper.class);
        SnapshotProperties properties = new SnapshotProperties();
        properties.setAutoRetainCount(2);
        SnapshotService service = new SnapshotService(mock(WorkspaceService.class),
                mock(WorkspaceGitService.class), mock(SnapshotArchiveService.class), mapper,
                properties, mock(SnapshotArchiveStatusService.class),
                mock(ApplicationEventPublisher.class));
        Workspace workspace = new Workspace();
        workspace.setId(7L);
        workspace.setNamespace("c7-u3");
        List<CodeSnapshot> current = new ArrayList<>(List.of(snapshot(1), snapshot(2), snapshot(3), snapshot(4)));
        when(mapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<CodeSnapshot> page = invocation.getArgument(0);
            page.setRecords(new ArrayList<>(current));
            return page;
        });
        when(mapper.deleteByIds(any())).thenAnswer(invocation -> {
            List<Long> ids = invocation.getArgument(0);
            current.removeIf(item -> ids.contains(item.getId()));
            return ids.size();
        });

        service.pruneRetention(workspace);

        assertThat(current).extracting(CodeSnapshot::getId).containsExactly(1L, 2L);
        ArgumentCaptor<Page<CodeSnapshot>> pages = ArgumentCaptor.forClass(Page.class);
        verify(mapper, org.mockito.Mockito.times(2)).selectPage(pages.capture(), any());
        assertThat(pages.getAllValues()).allSatisfy(page -> assertThat(page.getSize()).isEqualTo(100L));
    }

    private static CodeSnapshot snapshot(long id) {
        CodeSnapshot snapshot = new CodeSnapshot();
        snapshot.setId(id);
        snapshot.setType(CodeSnapshot.TYPE_AUTO);
        return snapshot;
    }
}
