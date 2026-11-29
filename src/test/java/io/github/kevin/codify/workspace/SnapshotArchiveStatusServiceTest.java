package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("快照归档状态服务")
class SnapshotArchiveStatusServiceTest {

    private final CodeSnapshotMapper snapshotMapper = mock(CodeSnapshotMapper.class);
    private final SnapshotArchiveStatusService service =
            new SnapshotArchiveStatusService(snapshotMapper);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), CodeSnapshot.class);
    }

    @Test
    @DisplayName("待归档任务只投影状态更新所需字段并限制批量大小")
    void pendingTasksMapLimitedSnapshots() {
        CodeSnapshot snapshot = new CodeSnapshot();
        snapshot.setId(4L);
        snapshot.setWorkspaceId(9L);
        snapshot.setGitCommit("commit-4");
        snapshot.setFileCount(6);
        when(snapshotMapper.selectPending(CodeSnapshot.ARCHIVE_PENDING,
                List.of(CodeSnapshot.TYPE_MANUAL, CodeSnapshot.TYPE_SUBMIT), 20))
                .thenReturn(List.of(snapshot));

        assertThat(service.pendingTasks()).containsExactly(
                new SnapshotArchiveStatusService.ArchiveTask(4L, 9L, "commit-4", 6));
    }

    @Test
    @DisplayName("归档成功独立事务写入存储信息并清除失败原因")
    void markDoneUpdatesArchiveFields() {
        service.markDone(4L, "namespace/snap-4.zip", 2048L, 6);

        LambdaUpdateWrapper<CodeSnapshot> wrapper = captureUpdate();
        assertThat(wrapper.getSqlSegment()).contains("id");
        assertThat(wrapper.getSqlSet()).contains("storage_key", "size_bytes", "file_count",
                "archive_status", "archive_fail_reason");
        assertThat(wrapper.getParamNameValuePairs().values())
                .containsExactlyInAnyOrder(4L, "namespace/snap-4.zip", 2048L, 6,
                        null, CodeSnapshot.ARCHIVE_DONE);
    }

    @Test
    @DisplayName("归档失败独立事务保留待重试状态并记录原因")
    void markPendingRecordsFailureReason() {
        service.markPending(4L, "storage unavailable");

        LambdaUpdateWrapper<CodeSnapshot> wrapper = captureUpdate();
        assertThat(wrapper.getSqlSegment()).contains("id");
        assertThat(wrapper.getSqlSet()).contains("archive_status", "archive_fail_reason");
        assertThat(wrapper.getParamNameValuePairs().values())
                .containsExactlyInAnyOrder(4L, CodeSnapshot.ARCHIVE_PENDING, "storage unavailable");
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private LambdaUpdateWrapper<CodeSnapshot> captureUpdate() {
        ArgumentCaptor<LambdaUpdateWrapper<CodeSnapshot>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(snapshotMapper).update(isNull(), captor.capture());
        return captor.getValue();
    }
}
