package io.github.kevin.codify.workspace;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.web.dto.resp.SubmissionArchiveDTO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssignmentExportService {

    private static final int MAX_SUBMISSIONS = 500;
    private static final long MAX_TOTAL_BYTES = 128L * 1024 * 1024;

    private final SubmissionService submissionService;
    private final SnapshotService snapshotService;
    private final ObjectMapper objectMapper;

    public SubmissionArchiveDTO export(Long assignmentId) throws IOException {
        submissionService.authorizedAssignmentCourseId(assignmentId);
        var submissions = submissionService.listForAssignment(assignmentId);
        if (submissions.size() > MAX_SUBMISSIONS) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "单次最多导出 500 份提交，请缩小作业提交范围");
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        List<ManifestEntry> manifest = new ArrayList<>();
        long totalBytes = 0;
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            for (var submission : submissions) {
                CodeSnapshot snapshot = snapshotService.get(submission.snapshotId());
                if (!submission.gitCommit().equals(snapshot.getGitCommit())) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "提交与冻结快照版本不一致：" + submission.id());
                }
                byte[] content = snapshotService.archiveSnapshotZip(snapshot.getId());
                String entry = "submission-" + submission.id() + "-attempt" + submission.attemptNo() + ".zip";
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(content);
                zip.closeEntry();
                totalBytes += content.length;
                manifest.add(new ManifestEntry(submission.id(), submission.studentId(),
                        submission.username(), submission.attemptNo(), submission.gitCommit(),
                        submission.status(), entry));
                if (totalBytes > MAX_TOTAL_BYTES) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "整作业导出超过 128 MB 上限，请使用单份提交下载");
                }
            }
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(objectMapper.writeValueAsBytes(manifest));
            zip.closeEntry();
        }
        return new SubmissionArchiveDTO(buffer.toByteArray(),
                "assignment-" + assignmentId + "-submissions.zip");
    }

    private record ManifestEntry(Long submissionId, Long studentId, String username,
                                 Integer attemptNo, String gitCommit, String status,
                                 String archive) {
    }
}
