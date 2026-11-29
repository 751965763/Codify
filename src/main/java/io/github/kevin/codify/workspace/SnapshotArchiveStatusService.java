package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SnapshotArchiveStatusService {

    private final CodeSnapshotMapper snapshotMapper;

    public record ArchiveTask(Long id, Long workspaceId, String gitCommit, int fileCount) {
    }

    @Transactional(readOnly = true)
    public List<ArchiveTask> pendingTasks() {
        return snapshotMapper.selectPending(CodeSnapshot.ARCHIVE_PENDING,
                        List.of(CodeSnapshot.TYPE_MANUAL, CodeSnapshot.TYPE_SUBMIT), 20).stream()
                .map(snapshot -> new ArchiveTask(snapshot.getId(), snapshot.getWorkspaceId(),
                        snapshot.getGitCommit(), snapshot.getFileCount()))
                .toList();
    }

    @Transactional
    public void markDone(Long id, String storageKey, long sizeBytes, int fileCount) {
        snapshotMapper.update(null, new LambdaUpdateWrapper<CodeSnapshot>()
                .eq(CodeSnapshot::getId, id)
                .set(CodeSnapshot::getStorageKey, storageKey)
                .set(CodeSnapshot::getSizeBytes, sizeBytes)
                .set(CodeSnapshot::getFileCount, fileCount)
                .set(CodeSnapshot::getArchiveStatus, CodeSnapshot.ARCHIVE_DONE)
                .set(CodeSnapshot::getArchiveFailReason, null));
    }

    @Transactional
    public void markPending(Long id, String reason) {
        snapshotMapper.update(null, new LambdaUpdateWrapper<CodeSnapshot>()
                .eq(CodeSnapshot::getId, id)
                .set(CodeSnapshot::getArchiveStatus, CodeSnapshot.ARCHIVE_PENDING)
                .set(CodeSnapshot::getArchiveFailReason, reason));
    }
}
