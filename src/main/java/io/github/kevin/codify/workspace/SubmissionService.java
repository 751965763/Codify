package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.SysMessage;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.SysMessageMapper;
import io.github.kevin.codify.mapper.projection.SubmissionDetailRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 作业提交服务（Sprint 4，FR-05-02/03/04/07）。
 *
 * <p>提交被建模为一次 Git 事件：SUBMIT 归档快照（commit + 全量 zip）→
 * 推送课程仓库分支 refs/heads/a{作业}-u{用户} → 生成提交单（序号/commit/文件清单）→
 * 站内消息反馈。截止/迟交/次数控制按 FR-05-04。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubmissionService {

    private static final Pattern SUBMISSION_BRANCH = Pattern.compile("a(\\d+)-u(\\d+)");

    private final AssignmentService assignmentService;
    private final WorkspaceService workspaceService;
    private final SnapshotService snapshotService;
    private final WorkspaceGitService gitService;
    private final CourseService courseService;
    private final CodeSubmissionMapper submissionMapper;
    private final SysMessageMapper messageMapper;
    private final SubmissionAttachmentService attachmentService;
    private final AssignmentTargetService targetService;
    private final ApplicationEventPublisher eventPublisher;

    record SubmissionPushEvent(Long submissionId, Path gitBase, Long courseId, Path workTree,
                               String branch, String gitCommit) {
    }

    /** 课程仓库根目录。 */
    @Value("${codify.git.base-dir:./data/git}")
    private String gitBaseDir;

    /** 提交结果（FR-05-03 提交单核心字段）。 */
    public record SubmitResult(Long submissionId, Integer attemptNo, String gitCommit,
                               String status, Long snapshotId, String message,
                               String syncStatus) {
    }

    /**
     * 学生提交作业（SRS：POST /api/v1/submissions）。
     *
     * @param lateReason    迟交原因（已截止且允许迟交时必填，FR-05-04）
     * @param attachmentIds 随本次提交绑定的附件（V1.3，可选；须为本人已上传的临时附件）
     */
    @Transactional
    public SubmitResult submit(Long userId, Long assignmentId, String lateReason,
                               List<Long> attachmentIds)
            throws java.io.IOException, org.eclipse.jgit.api.errors.GitAPIException {
        EduAssignment assignment = assignmentService.get(assignmentId);
        Long courseId = assignment.getCourseId();

        // 1) 数据范围：学生须已选课（教师代交不做，超管放行）；G2 追加发布范围校验与小组快照
        boolean superAdmin = cn.dev33.satoken.stp.StpUtil.hasRole("super-admin");
        AssignmentTargetService.StudentScope scope = null;
        if (!superAdmin) {
            workspaceService.assertCourseAccess(courseId, userId);
            scope = targetService.studentScope(courseId, userId);
            targetService.assertSubmissionAllowed(assignmentId,
                    targetService.indexCourse(courseId), scope);
        }

        // 2) 发布状态：学生不可提交草稿/已下线作业
        if (!superAdmin && (assignment.getStatus() == null || assignment.getStatus() != 1)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "该作业已下线，暂不可提交");
        }

        // 3) 截止与迟交控制（FR-05-04）
        AssignmentService.DeadlineState deadlineState = assignmentService.deadlineState(assignment);
        String status = CodeSubmission.STATUS_SUBMITTED;
        if (deadlineState == AssignmentService.DeadlineState.CLOSED) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "作业已截止（" + assignment.getDeadline() + "），提交入口已关闭");
        }
        if (deadlineState == AssignmentService.DeadlineState.LATE_ALLOWED) {
            if (lateReason == null || lateReason.isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "迟交必须填写原因");
            }
            status = CodeSubmission.STATUS_LATE;
        }

        // 3) 提交次数控制（FR-05-01 maxAttempts）
        long used = submissionMapper.selectCount(new QueryWrapper<CodeSubmission>()
                .eq("assignment_id", assignmentId).eq("student_id", userId));
        if (used >= assignment.getMaxAttempts()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "已达最大提交次数（" + assignment.getMaxAttempts() + " 次）");
        }

        // 4) 获取工作区并创建 SUBMIT 归档快照（FR-04-03：完整归档 + Git 元数据）
        Workspace ws = workspaceService.getOrCreate(userId, courseId);
        SnapshotService.CreateResult snapshotResult = snapshotService.create(
                ws, CodeSnapshot.TYPE_SUBMIT, assignment.getTitle());
        SnapshotDTO snapshot = snapshotResult.snapshot();

        // 5) 课程仓库推送在数据库提交后执行，避免远程调用占用事务连接。

        // 6) 提交单（FR-05-03）：序号、commit 号、快照引用；完整文件清单经快照接口查看
        CodeSubmission submission = new CodeSubmission();
        submission.setAssignmentId(assignmentId);
        submission.setWorkspaceId(ws.getId());
        submission.setStudentId(userId);
        submission.setGroupId(scope == null ? null : scope.groupId());
        submission.setSnapshotId(snapshot.id());
        submission.setAttemptNo((int) used + 1);
        submission.setGitCommit(snapshot.gitCommit());
        submission.setStatus(status);
        submission.setSyncStatus(CodeSubmission.SYNC_PENDING);
        submission.setSyncFailReason(null);
        submission.setSyncedAt(null);
        submission.setLateReason(status.equals(CodeSubmission.STATUS_LATE) ? lateReason : null);
        submission.setSubmittedAt(LocalDateTime.now());
        submissionMapper.insert(submission);

        // 6.1) 附件绑定（V1.3）：同一事务内校验归属并冻结，失败则整笔提交回滚
        attachmentService.bindToSubmission(userId, assignmentId, submission.getId(), attachmentIds);

        // 7) 站内消息反馈（FR-05-07）
        notify(userId, "SUBMIT_SUCCESS", String.format(
                "{\"assignmentId\":%d,\"title\":\"%s\",\"attemptNo\":%d,\"commit\":\"%s\",\"status\":\"%s\"}",
                assignmentId, assignment.getTitle(), submission.getAttemptNo(),
                snapshot.gitCommit(), status));
        Path gitBase = Path.of(gitBaseDir);
        eventPublisher.publishEvent(new SubmissionPushEvent(submission.getId(), gitBase, courseId,
                workspaceService.workspaceRoot().resolve(ws.getNamespace()),
                "a" + assignmentId + "-u" + userId, snapshot.gitCommit()));

        return new SubmitResult(submission.getId(), submission.getAttemptNo(),
                snapshot.gitCommit(), status, snapshot.id(),
                "提交成功：第 " + submission.getAttemptNo() + " 次提交，commit "
                        + snapshot.gitCommit().substring(0, 8), CodeSubmission.SYNC_PENDING);
    }

    /** 全班提交列表（FR-05-05）：任课教师查看，含未提交学生。 */
    @Transactional(readOnly = true)
    public List<SubmissionRow> listForAssignment(Long assignmentId) {
        EduAssignment assignment = assignmentService.get(assignmentId);
        courseService.assertCourseManageable(assignment.getCourseId());
        return submissionMapper.selectDetailsByAssignment(assignmentId).stream()
                .map(this::toRow).toList();
    }

    @Transactional(readOnly = true)
    public List<SubmissionRow> listMineForAssignment(Long assignmentId) {
        EduAssignment assignment = assignmentService.get(assignmentId);
        Long userId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsLong();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        if (!cn.dev33.satoken.stp.StpUtil.hasRole("super-admin")) {
            workspaceService.assertCourseAccess(assignment.getCourseId(), userId);
        }
        return submissionMapper.selectDetailsByAssignmentAndStudent(assignmentId, userId).stream()
                .map(this::toRow).toList();
    }

    @Transactional(readOnly = true)
    public AssignmentSubmissionScope assignmentSubmissionScope(Long assignmentId) {
        Long courseId = authorizedAssignmentCourseId(assignmentId);
        return new AssignmentSubmissionScope(courseId,
                submissionMapper.selectStudentIdsByAssignment(assignmentId));
    }

    @Transactional(readOnly = true)
    public Long authorizedAssignmentCourseId(Long assignmentId) {
        EduAssignment assignment = assignmentService.get(assignmentId);
        courseService.assertCourseManageable(assignment.getCourseId());
        return assignment.getCourseId();
    }

    @Transactional(readOnly = true)
    public Long authorizedBranchCourseId(Long assignmentId, String branch) {
        Long courseId = authorizedAssignmentCourseId(assignmentId);
        var matcher = SUBMISSION_BRANCH.matcher(branch == null ? "" : branch);
        if (!matcher.matches()) {
            throw new BusinessException(ApiCode.NOT_FOUND, "Gitea 分支不存在");
        }
        final Long studentId;
        try {
            if (!Long.valueOf(matcher.group(1)).equals(assignmentId)) {
                throw new BusinessException(ApiCode.NOT_FOUND, "Gitea 分支不存在");
            }
            studentId = Long.valueOf(matcher.group(2));
        } catch (NumberFormatException e) {
            throw new BusinessException(ApiCode.NOT_FOUND, "Gitea 分支不存在");
        }
        Long submissions = submissionMapper.selectCount(new QueryWrapper<CodeSubmission>()
                .eq("assignment_id", assignmentId).eq("student_id", studentId));
        if (submissions == 0) {
            throw new BusinessException(ApiCode.NOT_FOUND, "Gitea 分支不存在");
        }
        return courseId;
    }

    @Transactional(readOnly = true)
    public SubmissionRow authorizedRow(Long submissionId, Long userId) {
        CodeSubmission submission = get(submissionId);
        assertAccess(submission, userId);
        return toRow(requiredDetail(submissionId));
    }

    /**
     * 重试前重新校验权限、课程、工作区、学生与冻结快照；返回原提交的同步事件。
     * 远程推送与状态写回由 SubmissionSyncService 在事务外执行。
     */
    @Transactional(readOnly = true)
    public SubmissionPushEvent prepareSyncRetry(Long submissionId, Long userId) {
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        CodeSubmission submission = get(submissionId);
        EduAssignment assignment = assignmentService.get(submission.getAssignmentId());
        boolean owner = userId.equals(submission.getStudentId());
        if (!owner && !cn.dev33.satoken.stp.StpUtil.hasRole("super-admin")) {
            courseService.assertCourseManageable(assignment.getCourseId());
        } else if (owner && !cn.dev33.satoken.stp.StpUtil.hasRole("super-admin")) {
            workspaceService.assertCourseAccess(assignment.getCourseId(), userId);
        }
        WorkspaceService.WorkspaceRef workspace =
                workspaceService.getWorkspaceRefById(submission.getWorkspaceId());
        CodeSnapshot snapshot = snapshotService.get(submission.getSnapshotId());
        if (!java.util.Objects.equals(assignment.getCourseId(), workspace.courseId())
                || !java.util.Objects.equals(submission.getStudentId(), workspace.userId())
                || !java.util.Objects.equals(submission.getWorkspaceId(), snapshot.getWorkspaceId())
                || !java.util.Objects.equals(submission.getGitCommit(), snapshot.getGitCommit())
                || submission.getGitCommit() == null || submission.getGitCommit().isBlank()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "提交记录归属或冻结版本校验失败");
        }
        if (!CodeSubmission.SYNC_FAILED.equals(submission.getSyncStatus())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "只有同步失败的提交可以重试");
        }
        return new SubmissionPushEvent(submission.getId(), Path.of(gitBaseDir),
                assignment.getCourseId(), workspaceService.workspaceRoot().resolve(workspace.namespace()),
                "a" + assignment.getId() + "-u" + submission.getStudentId(), submission.getGitCommit());
    }

    @Transactional(readOnly = true)
    public SubmissionRow getRow(Long submissionId) {
        return toRow(requiredDetail(submissionId));
    }

    private SubmissionDetailRow requiredDetail(Long submissionId) {
        SubmissionDetailRow row = submissionMapper.selectDetailById(submissionId);
        if (row == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "提交记录不存在");
        }
        return row;
    }

    @Transactional(readOnly = true)
    CodeSubmission get(Long id) {
        CodeSubmission submission = submissionMapper.selectById(id);
        if (submission == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "提交记录不存在");
        }
        return submission;
    }

    /** 登记成绩与评语（FR-05-05）。 */
    @Transactional
    CodeSubmission grade(Long submissionId, Integer score, String comment, Long graderId) {
        CodeSubmission submission = get(submissionId);
        EduAssignment assignment = assignmentService.get(submission.getAssignmentId());
        courseService.assertCourseManageable(assignment.getCourseId());
        if (score != null && (score < 0 || score > 100)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "成绩范围 0-100");
        }
        submission.setScore(score);
        submission.setComment(comment);
        submission.setGradedBy(graderId);
        submission.setGradedAt(LocalDateTime.now());
        if (score == null) {
            // 撤销评分：同步清空分数来源，避免残留「小组分」标记
            submission.setScoreSource(null);
            submissionMapper.update(null, new UpdateWrapper<CodeSubmission>()
                    .eq("id", submissionId)
                    .set("score", null)
                    .set("comment", comment)
                    .set("score_source", null)
                    .set("graded_by", graderId)
                    .set("graded_at", submission.getGradedAt()));
        } else {
            // 个人评分优先：标记来源为 INDIVIDUAL，小组评分不再覆盖该成员（G3 口径）
            submission.setScoreSource(GroupGradeService.SCORE_SOURCE_INDIVIDUAL);
            submissionMapper.updateById(submission);
        }
        // 通知学生成绩登记（FR-05-07）
        notify(submission.getStudentId(), "SUBMIT_GRADED", String.format(
                "{\"assignmentId\":%d,\"attemptNo\":%d,\"score\":%s}",
                submission.getAssignmentId(), submission.getAttemptNo(),
                score == null ? "null" : score));
        return submission;
    }

    /** Controller-facing grading operation returning the enriched row. */
    @Transactional
    public SubmissionRow gradeRow(Long submissionId, Integer score, String comment, Long graderId) {
        Long id = grade(submissionId, score, comment, graderId).getId();
        return toRow(requiredDetail(id));
    }

    /** 提交记录可访问性：本人或任课教师。 */
    void assertAccess(CodeSubmission submission, Long userId) {
        if (userId.equals(submission.getStudentId())) {
            return;
        }
        if (cn.dev33.satoken.stp.StpUtil.hasRole("super-admin")) {
            return;
        }
        EduAssignment assignment = assignmentService.get(submission.getAssignmentId());
        courseService.assertCourseManageable(assignment.getCourseId());
    }

    private SubmissionRow toRow(SubmissionDetailRow row) {
        return new SubmissionRow(row.id(), row.assignmentId(), row.snapshotId(), row.studentId(),
                row.username(), row.nickname(), row.attemptNo(), row.gitCommit(), row.status(),
                row.lateReason(), row.score(), row.comment(), row.fileCount(), row.sizeBytes(),
                row.submittedAt(), row.gradedAt(), row.scoreSource(), row.syncStatus(),
                row.syncFailReason(), row.syncedAt());
    }

    public record AssignmentSubmissionScope(Long courseId, List<Long> studentIds) {
    }

    public record SubmissionRow(Long id, Long assignmentId, Long snapshotId, Long studentId,
                                String username, String nickname, Integer attemptNo, String gitCommit,
                                String status, String lateReason, Integer score, String comment,
                                Integer fileCount, Long sizeBytes, LocalDateTime submittedAt,
                                LocalDateTime gradedAt, String scoreSource,
                                String syncStatus, String syncFailReason,
                                LocalDateTime syncedAt) {
    }

    private void notify(Long userId, String type, String payloadJson) {
        try {
            SysMessage message = new SysMessage();
            message.setUserId(userId);
            message.setType(type);
            message.setPayloadJson(payloadJson);
            message.setCreatedAt(LocalDateTime.now());
            messageMapper.insert(message);
        } catch (Exception e) {
            log.warn("站内消息写入失败 userId={} type={}: {}", userId, type, e.getMessage());
        }
    }
}
