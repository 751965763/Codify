package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 作业提交同步状态写回；条件更新避免并发重试互相覆盖。 */
@Service
@RequiredArgsConstructor
public class SubmissionSyncStatusService {

    private final CodeSubmissionMapper submissionMapper;

    @Transactional
    public boolean claimFailedForRetry(Long submissionId, String gitCommit) {
        return submissionMapper.update(null, new LambdaUpdateWrapper<CodeSubmission>()
                .eq(CodeSubmission::getId, submissionId)
                .eq(CodeSubmission::getGitCommit, gitCommit)
                .eq(CodeSubmission::getSyncStatus, CodeSubmission.SYNC_FAILED)
                .set(CodeSubmission::getSyncStatus, CodeSubmission.SYNC_PENDING)
                .set(CodeSubmission::getSyncFailReason, null)
                .set(CodeSubmission::getSyncedAt, null)) > 0;
    }

    @Transactional
    public void markDone(Long submissionId, String gitCommit) {
        submissionMapper.update(null, new LambdaUpdateWrapper<CodeSubmission>()
                .eq(CodeSubmission::getId, submissionId)
                .eq(CodeSubmission::getGitCommit, gitCommit)
                .eq(CodeSubmission::getSyncStatus, CodeSubmission.SYNC_PENDING)
                .set(CodeSubmission::getSyncStatus, CodeSubmission.SYNC_SYNCED)
                .set(CodeSubmission::getSyncFailReason, null)
                .set(CodeSubmission::getSyncedAt, LocalDateTime.now()));
    }

    @Transactional
    public void markFailed(Long submissionId, String gitCommit, String reason) {
        submissionMapper.update(null, new LambdaUpdateWrapper<CodeSubmission>()
                .eq(CodeSubmission::getId, submissionId)
                .eq(CodeSubmission::getGitCommit, gitCommit)
                .eq(CodeSubmission::getSyncStatus, CodeSubmission.SYNC_PENDING)
                .set(CodeSubmission::getSyncStatus, CodeSubmission.SYNC_FAILED)
                .set(CodeSubmission::getSyncFailReason, reason)
                .set(CodeSubmission::getSyncedAt, null));
    }
}
