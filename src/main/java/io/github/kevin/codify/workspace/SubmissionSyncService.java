package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.springframework.stereotype.Service;

/** 作业提交同步：固定原 commit 推送本地课程仓库与 Gitea，失败状态可安全重试。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubmissionSyncService {

    private final SubmissionService submissionService;
    private final SubmissionSyncStatusService statusService;
    private final WorkspaceGitService gitService;
    private final GiteaService giteaService;

    /** 数据库提交后执行；不持有提交请求的事务。 */
    void syncAfterCommit(SubmissionService.SubmissionPushEvent event) {
        synchronize(event);
    }

    /** 学生仅可重试本人提交，教师仅可重试所任课程提交；远程调用在事务外。 */
    public SubmissionService.SubmissionRow retry(Long submissionId, Long userId) {
        SubmissionService.SubmissionPushEvent event =
                submissionService.prepareSyncRetry(submissionId, userId);
        if (!statusService.claimFailedForRetry(event.submissionId(), event.gitCommit())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "提交正在同步或无需重试");
        }
        synchronize(event);
        return submissionService.getRow(submissionId);
    }

    private void synchronize(SubmissionService.SubmissionPushEvent event) {
        String stage = "本地课程仓库";
        try {
            gitService.ensureCourseBareRepo(event.gitBase(), event.courseId());
            gitService.pushToCourseRepo(event.workTree(),
                    gitService.courseRepoPath(event.gitBase(), event.courseId()),
                    event.branch(), event.gitCommit());
            stage = "Gitea";
            giteaService.pushSubmission(event.workTree(), event.courseId(),
                    event.branch(), event.gitCommit());
            statusService.markDone(event.submissionId(), event.gitCommit());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            markFailed(event, stage + "同步中断，请稍后重试");
        } catch (IOException | GitAPIException | RuntimeException e) {
            markFailed(event, failureReason(stage, e));
        }
    }

    private void markFailed(SubmissionService.SubmissionPushEvent event, String reason) {
        statusService.markFailed(event.submissionId(), event.gitCommit(), reason);
        log.warn("作业提交同步失败 submissionId={} courseId={} commit={} reason={}",
                event.submissionId(), event.courseId(), event.gitCommit(), reason);
    }

    private String failureReason(String stage, Exception error) {
        String message = error.getMessage();
        if (message != null && message.matches("Gitea API [0-9]{3}.*")) {
            String reason = stage + "同步失败：" + message;
            return reason.length() <= 500 ? reason : reason.substring(0, 500);
        }
        return stage + "同步失败，请检查服务配置或网络后重试（"
                + error.getClass().getSimpleName() + "）";
    }
}
