package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.web.dto.resp.SubmissionArchiveDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionPreviewDTO;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SubmissionFacadeServiceImpl implements SubmissionFacadeService {

    private static final long TOKEN_TTL_SECONDS = 3600;
    private final SubmissionService submissionService;
    private final SnapshotService snapshotService;
    private final WorkspaceService workspaceService;
    private final Environment environment;
    private final AssignmentExportService assignmentExportService;

    @Value("${codify.preview.snapshot-url-template:http://localhost:8080/api/v1/preview/snapshot/{snapshotId}/{token}/}")
    private String snapshotUrlTemplate;

    @Override
    public SubmissionService.SubmissionRow detail(Long id) {
        return submissionService.authorizedRow(id, StpUtil.getLoginIdAsLong());
    }

    @Override
    public SubmissionPreviewDTO preview(Long id) {
        CodeSubmission submission = authorizedSubmission(id);
        long snapshotId = submission.getSnapshotId();
        long expiresAt = System.currentTimeMillis() / 1000 + TOKEN_TTL_SECONDS;
        String payload = "snap:" + snapshotId + ":" + expiresAt;
        String token = snapshotId + "." + expiresAt + "." + hmac(payload);
        String url = snapshotUrlTemplate.replace("{snapshotId}", String.valueOf(snapshotId))
                .replace("{token}", token);
        return new SubmissionPreviewDTO(
                "allow-scripts allow-forms allow-modals allow-popups", url);
    }

    @Override
    public SubmissionArchiveDTO archive(Long id) throws IOException {
        CodeSubmission submission = authorizedSubmission(id);
        CodeSnapshot snapshot = snapshotService.get(submission.getSnapshotId());
        var workspace = workspaceService.getWorkspaceById(snapshot.getWorkspaceId());
        try {
            byte[] content = snapshotService.archiveCommit(workspace, snapshot.getGitCommit());
            return new SubmissionArchiveDTO(content,
                    "submission-" + id + "-attempt" + submission.getAttemptNo() + ".zip");
        } catch (org.eclipse.jgit.api.errors.GitAPIException e) {
            throw new IOException("归档导出失败：" + e.getMessage(), e);
        }
    }

    @Override
    public SubmissionArchiveDTO exportAssignment(Long assignmentId) throws IOException {
        return assignmentExportService.export(assignmentId);
    }

    private CodeSubmission authorizedSubmission(Long id) {
        CodeSubmission submission = submissionService.get(id);
        submissionService.assertAccess(submission, StpUtil.getLoginIdAsLong());
        return submission;
    }

    private String hmac(String payload) {
        String secret = environment.getProperty("sa-token.jwt-secret");
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("缺少预览签名密钥 sa-token.jwt-secret");
        }
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] signature = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(signature);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC 不可用", e);
        }
    }
}
