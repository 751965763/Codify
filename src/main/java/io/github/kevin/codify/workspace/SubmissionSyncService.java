package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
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
        if (isStoragePermissionError(error)) {
            // 挂载卷属主/权限错误（如旧卷由 root 初始化，而应用以非 root 运行）时，
            // JGit 只会在外层抛 TransportException，若按“网络/配置”提示会误导排查方向。
            return stage + "同步失败：服务器仓库或工作区目录不可写（Permission denied），"
                    + "请管理员检查 /srv/git、/srv/workspaces 挂载卷属主与读写权限后重试";
        }
        String message = error.getMessage();
        if (message != null && message.matches("Gitea API [0-9]{3}.*")) {
            String reason = stage + "同步失败：" + message;
            return reason.length() <= 500 ? reason : reason.substring(0, 500);
        }
        return stage + "同步失败，请检查服务配置或网络后重试（"
                + error.getClass().getSimpleName() + "）";
    }

    /**
     * 沿异常链识别本地文件系统权限/只读类故障。
     *
     * <p>典型形态：JGit 推送时服务端解包写 objects 失败，外层是
     * {@code TransportException}，根因是 {@code IOException: Permission denied}
     * 或 {@link AccessDeniedException}；JGit 全局配置锁失败则表现为
     * {@code config.lock} / {@code Cannot lock}。
     */
    static boolean isStoragePermissionError(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof AccessDeniedException) {
                return true;
            }
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase();
                if (lower.contains("permission denied")
                        || lower.contains("accessdenied")
                        || lower.contains("read-only file system")
                        || lower.contains("config.lock")
                        || lower.contains("cannot lock")) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }
}
