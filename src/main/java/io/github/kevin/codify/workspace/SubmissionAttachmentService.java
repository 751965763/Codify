package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.config.AttachmentProperties;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.SubmissionAttachment;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.SubmissionAttachmentMapper;
import io.github.kevin.codify.mapper.projection.SubmissionAttachmentCount;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.SubmissionAttachmentCountDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionAttachmentDTO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 作业提交附件服务（V1.3）。
 *
 * <p>提交仍以代码快照为必要条件，附件只是可选的说明文档：先在提交前上传成「临时态」
 * （{@code submission_id} 为空），由 {@link #bindToSubmission} 在提交事务内绑定，绑定后冻结。
 * 存储根与 {@code codify.upload.dir} 分离，不注册静态映射，读取一律经鉴权接口。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubmissionAttachmentService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final AttachmentProperties properties;
    private final SubmissionAttachmentMapper attachmentMapper;
    private final CodeSubmissionMapper submissionMapper;
    private final AssignmentService assignmentService;
    private final CourseService courseService;
    private final WorkspaceService workspaceService;

    /** 下载/预览的二进制内容与响应元数据。 */
    public record AttachmentFile(String fileName, String contentType, byte[] content) {
    }

    /**
     * 上传附件（临时态）。
     *
     * @param assignmentId 目标作业；提交时须与提交的作业一致
     */
    @Transactional
    public SubmissionAttachmentDTO upload(Long userId, Long assignmentId, MultipartFile file) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        if (assignmentId == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "作业 ID 不能为空");
        }
        EduAssignment assignment = assignmentService.get(assignmentId);
        if (!StpUtil.hasRole("super-admin")) {
            workspaceService.assertCourseAccess(assignment.getCourseId(), userId);
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件不能为空");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "读取上传文件失败");
        }
        String extension = AttachmentTypes.normalizeExtension(file.getOriginalFilename());
        AttachmentTypes.assertContentMatches(extension, bytes);

        long pending = attachmentMapper.selectCount(new QueryWrapper<SubmissionAttachment>()
                .eq("assignment_id", assignmentId)
                .eq("uploader_id", userId)
                .isNull("submission_id"));
        if (pending >= AttachmentTypes.MAX_PER_SUBMISSION) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "一次提交最多附 " + AttachmentTypes.MAX_PER_SUBMISSION
                            + " 个文件，请先提交作业或删除已上传的附件");
        }

        SubmissionAttachment entity = new SubmissionAttachment();
        entity.setAssignmentId(assignmentId);
        entity.setSubmissionId(null);
        entity.setUploaderId(userId);
        entity.setFileName(AttachmentTypes.displayName(file.getOriginalFilename(), extension));
        entity.setExtension(extension);
        entity.setPreviewKind(AttachmentTypes.previewKind(extension));
        entity.setContentType(AttachmentTypes.contentType(extension));
        entity.setSizeBytes((long) bytes.length);
        entity.setSha256(sha256(bytes));
        entity.setStoredPath(store(extension, bytes));
        attachmentMapper.insert(entity);
        log.info("作业附件已上传 assignmentId={} attachmentId={} size={}",
                assignmentId, entity.getId(), bytes.length);
        return toDto(entity);
    }

    /** 提交事务内绑定附件：必须属于本人、同一作业、且仍处于临时态。 */
    @Transactional
    public void bindToSubmission(Long userId, Long assignmentId, Long submissionId,
                                 List<Long> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return;
        }
        if (attachmentIds.stream().anyMatch(Objects::isNull)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件 ID 不能为空");
        }
        List<Long> ids = attachmentIds.stream().distinct().toList();
        if (ids.size() != attachmentIds.size()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件列表包含重复项");
        }
        if (ids.size() > AttachmentTypes.MAX_PER_SUBMISSION) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "一次提交最多附 " + AttachmentTypes.MAX_PER_SUBMISSION + " 个文件");
        }
        for (Long attachmentId : ids) {
            SubmissionAttachment attachment = attachmentMapper.selectById(attachmentId);
            if (attachment == null || !userId.equals(attachment.getUploaderId())) {
                throw new BusinessException(ApiCode.FORBIDDEN, "附件不存在或不属于当前用户");
            }
            if (!assignmentId.equals(attachment.getAssignmentId())) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件与本次提交的作业不匹配");
            }
            if (attachment.getSubmissionId() != null) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件已绑定其他提交，不能重复使用");
            }
            attachment.setSubmissionId(submissionId);
            attachmentMapper.updateById(attachment);
        }
    }

    /** 删除本人尚未提交的附件；已绑定提交的附件冻结，不允许删除。 */
    @Transactional
    public void deleteTemp(Long userId, Long attachmentId) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        SubmissionAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "附件不存在");
        }
        if (!userId.equals(attachment.getUploaderId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权操作该附件");
        }
        if (attachment.getSubmissionId() != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "附件已随提交冻结，不能删除");
        }
        attachmentMapper.deleteById(attachmentId);
        deleteQuietly(attachment.getStoredPath());
    }

    /** 某个提交的附件列表（本人或任课教师）。 */
    @Transactional(readOnly = true)
    public List<SubmissionAttachmentDTO> listBySubmission(Long submissionId, Long userId) {
        CodeSubmission submission = requireSubmission(submissionId);
        assertSubmissionAccess(submission, userId);
        return attachmentMapper.selectList(new QueryWrapper<SubmissionAttachment>()
                        .eq("submission_id", submissionId)
                        .orderByAsc("id")).stream()
                .map(this::toDto).toList();
    }

    /** 班级范围内各提交的附件数量（教师端列表展示「附件 N」，一次查询避免逐行请求）。 */
    @Transactional(readOnly = true)
    public List<SubmissionAttachmentCountDTO> countByAssignment(Long assignmentId) {
        EduAssignment assignment = assignmentService.get(assignmentId);
        courseService.assertCourseManageable(assignment.getCourseId());
        return attachmentMapper.countByAssignment(assignmentId).stream()
                .map(row -> new SubmissionAttachmentCountDTO(row.submissionId(), row.attachmentCount()))
                .toList();
    }

    /** 下载/预览二进制：临时态仅上传人可见，已绑定按「本人或任课教师」校验。 */
    @Transactional(readOnly = true)
    public AttachmentFile load(Long attachmentId, Long userId) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        SubmissionAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "附件不存在");
        }
        if (attachment.getSubmissionId() == null) {
            if (!userId.equals(attachment.getUploaderId())) {
                throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该附件");
            }
        } else {
            assertSubmissionAccess(requireSubmission(attachment.getSubmissionId()), userId);
        }
        Path file = resolve(attachment.getStoredPath());
        if (!Files.isRegularFile(file)) {
            throw new BusinessException(ApiCode.NOT_FOUND, "附件文件已丢失，请联系教师重新提交");
        }
        try {
            return new AttachmentFile(attachment.getFileName(), attachment.getContentType(),
                    Files.readAllBytes(file));
        } catch (IOException e) {
            log.error("读取附件失败 attachmentId={}", attachmentId, e);
            throw new BusinessException(ApiCode.INTERNAL, "读取附件失败");
        }
    }

    /** 清理超过保留期仍未随提交绑定的临时附件，返回删除条数。 */
    @Transactional
    public int purgeOrphaned(LocalDateTime before, int limit) {
        List<SubmissionAttachment> rows = attachmentMapper.selectList(
                new QueryWrapper<SubmissionAttachment>()
                        .isNull("submission_id")
                        .lt("created_at", before)
                        .orderByAsc("id")
                        .last("limit " + Math.max(1, limit)));
        for (SubmissionAttachment row : rows) {
            attachmentMapper.deleteById(row.getId());
            deleteQuietly(row.getStoredPath());
        }
        return rows.size();
    }

    private CodeSubmission requireSubmission(Long submissionId) {
        CodeSubmission submission = submissionMapper.selectById(submissionId);
        if (submission == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "提交记录不存在");
        }
        return submission;
    }

    /** 与 {@code SubmissionService#assertAccess} 同一口径：本人、超管或任课教师。 */
    private void assertSubmissionAccess(CodeSubmission submission, Long userId) {
        if (userId != null && userId.equals(submission.getStudentId())) {
            return;
        }
        if (StpUtil.hasRole("super-admin")) {
            return;
        }
        EduAssignment assignment = assignmentService.get(submission.getAssignmentId());
        courseService.assertCourseManageable(assignment.getCourseId());
    }

    private String store(String extension, byte[] bytes) {
        String month = LocalDate.now().format(MONTH);
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path root = Path.of(properties.getDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
            Path monthDir = WorkspacePathUtils.ensureInside(root, root.resolve(month));
            Files.createDirectories(monthDir);
            Path target = WorkspacePathUtils.ensureInside(monthDir, monthDir.resolve(fileName));
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
            return month + "/" + fileName;
        } catch (IOException e) {
            // 带上绝对路径：容器只读根文件系统 + 漏挂附件卷时，这是唯一能自解释的线索
            log.error("附件落盘失败 dir={}", root, e);
            throw new BusinessException(ApiCode.INTERNAL,
                    "附件保存失败：存储目录不可写（" + root + "），请联系管理员检查附件挂载卷");
        }
    }

    private Path resolve(String storedPath) {
        Path root = Path.of(properties.getDir()).toAbsolutePath().normalize();
        return WorkspacePathUtils.ensureInside(root, root.resolve(storedPath));
    }

    private void deleteQuietly(String storedPath) {
        try {
            Files.deleteIfExists(resolve(storedPath));
        } catch (IOException | RuntimeException e) {
            log.warn("删除附件文件失败 storedPath={}: {}", storedPath, e.getMessage());
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new BusinessException(ApiCode.INTERNAL, "计算附件摘要失败");
        }
    }

    private SubmissionAttachmentDTO toDto(SubmissionAttachment entity) {
        return new SubmissionAttachmentDTO(entity.getId(), entity.getSubmissionId(),
                entity.getFileName(), entity.getExtension(), entity.getPreviewKind(),
                entity.getContentType(), entity.getSizeBytes(), entity.getCreatedAt());
    }
}
