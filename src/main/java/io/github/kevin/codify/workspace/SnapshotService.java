package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import io.github.kevin.codify.web.dto.resp.PreviewFileDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 快照服务（Sprint 3，FR-04）。
 *
 * <p>快照 = 工作区仓库的一次 commit（元数据入 MySQL）；
 * MANUAL/SUBMIT 额外生成全量归档包入 MinIO（PENDING/DONE/FAILED + 重试，NFR-03）；
 * 回滚前自动 GUARD 快照保护当前状态（FR-04-05）；保留策略裁剪 AUTO 元数据（FR-04-06）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SnapshotService {

    /** 差异条目（FR-04-04）。 */
    public record DiffEntryDto(String changeType, String newPath, String oldPath) {
    }

    private final WorkspaceService workspaceService;
    private final WorkspaceGitService gitService;
    private final SnapshotArchiveService archiveService;
    private final CodeSnapshotMapper snapshotMapper;
    private final SnapshotProperties snapshotProperties;
    private final SnapshotArchiveStatusService archiveStatusService;
    private final ApplicationEventPublisher eventPublisher;

    /** 课程仓库根目录（由 codify.git.base-dir 提供）。 */
    @Value("${codify.git.base-dir:./data/git}")
    private String gitBaseDir;

    // ===================== 创建 =====================

    /** 创建结果：快照元数据 + 归档裁剪提示（FR-04-07 前端展示）。 */
    public record CreateResult(SnapshotDTO snapshot, List<String> trimmed) {
    }

    /** 数据库提交后执行的归档请求，避免远程存储占用数据库事务。 */
    record ArchiveEvent(CodeSnapshot snapshot, Workspace workspace, String gitCommit,
                        List<String> trimmed) {
    }

    /**
     * 创建快照（FR-04-01/02/03）。
     *
     * @param type  AUTO / MANUAL / SUBMIT / GUARD
     * @param label MANUAL 快照名称
     */
    @Transactional
    public CreateResult create(Long workspaceId, String type, String label)
            throws IOException, org.eclipse.jgit.api.errors.GitAPIException {
        return create(workspaceService.getWorkspaceById(workspaceId), type, label);
    }

    @Transactional
    CreateResult create(Workspace ws, String type, String label)
            throws IOException, org.eclipse.jgit.api.errors.GitAPIException {
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        gitService.ensureRepo(workTree);

        WorkspaceGitService.CommitResult commit = gitService.commitAll(workTree,
                switch (type) {
                    case CodeSnapshot.TYPE_AUTO -> "自动快照 " + LocalDateTime.now();
                    case CodeSnapshot.TYPE_MANUAL -> "手动快照：" + (label == null ? "" : label);
                    case CodeSnapshot.TYPE_SUBMIT -> "作业提交归档：" + (label == null ? "" : label);
                    case CodeSnapshot.TYPE_GUARD -> "回滚前自动保护快照";
                    default -> "快照";
                });

        CodeSnapshot snapshot = new CodeSnapshot();
        snapshot.setWorkspaceId(ws.getId());
        snapshot.setType(type);
        snapshot.setLabel(label);
        snapshot.setGitCommit(commit.commitId());
        snapshot.setFileCount(type.equals(CodeSnapshot.TYPE_AUTO) ? commit.changedFiles() : commit.totalFiles());
        snapshot.setSizeBytes(type.equals(CodeSnapshot.TYPE_AUTO) ? 0 : commit.totalBytes());
        snapshot.setCreatedAt(LocalDateTime.now());

        // MANUAL / SUBMIT：全量归档入 MinIO（FR-04-03）；失败进重试队列（NFR-03）
        if (type.equals(CodeSnapshot.TYPE_MANUAL) || type.equals(CodeSnapshot.TYPE_SUBMIT)) {
            snapshot.setArchiveStatus(CodeSnapshot.ARCHIVE_PENDING);
        } else {
            snapshot.setArchiveStatus(CodeSnapshot.ARCHIVE_NONE);
        }
        snapshotMapper.insert(snapshot);

        List<String> trimmed = new ArrayList<>();
        if (snapshot.getArchiveStatus().equals(CodeSnapshot.ARCHIVE_PENDING)) {
            eventPublisher.publishEvent(new ArchiveEvent(snapshot, ws, commit.commitId(), trimmed));
        }

        // 保留策略（FR-04-06）：裁剪 AUTO/GUARD 元数据，MANUAL/SUBMIT 全保留
        pruneRetention(ws);
        return new CreateResult(toDTO(snapshot), trimmed);
    }

    /** 归档重试（NFR-03）：PENDING 的 MANUAL/SUBMIT 快照定期重传。 */
    public int retryPendingArchives() {
        List<SnapshotArchiveStatusService.ArchiveTask> pending = archiveStatusService.pendingTasks();
        int done = 0;
        for (SnapshotArchiveStatusService.ArchiveTask task : pending) {
            try {
                Workspace ws = workspaceService.getWorkspaceById(task.workspaceId());
                byte[] zip = archiveCommit(ws, task.gitCommit());
                String key = ws.getNamespace() + "/snap-" + task.id() + ".zip";
                String storageKey = archiveService.upload(key, zip);
                archiveStatusService.markDone(task.id(), storageKey, (long) zip.length, task.fileCount());
                done++;
            } catch (Exception e) {
                archiveStatusService.markPending(task.id(), truncate(e.getMessage()));
                log.warn("归档重试失败 snapshot={} reason={}", task.id(), e.getMessage());
            }
        }
        return done;
    }

    // ===================== 查询 =====================

    @Transactional(readOnly = true)
    public PageResult<SnapshotDTO> page(Long workspaceId, long current, long size) {
        long pageCurrent = Math.max(1, current);
        long pageSize = Math.min(100, Math.max(1, size));
        return PageResult.of(snapshotMapper.selectPage(new Page<>(pageCurrent, pageSize),
                new QueryWrapper<CodeSnapshot>()
                        .eq("workspace_id", workspaceId)
                        .orderByDesc("created_at")).convert(SnapshotService::toDTO));
    }

    static SnapshotDTO toDTO(CodeSnapshot snapshot) {
        return new SnapshotDTO(snapshot.getId(), snapshot.getWorkspaceId(), snapshot.getType(),
                snapshot.getLabel(), snapshot.getStorageKey(), snapshot.getArchiveStatus(),
                snapshot.getArchiveFailReason(), snapshot.getGitCommit(), snapshot.getFileCount(),
                snapshot.getSizeBytes(), snapshot.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public SnapshotDTO getSnapshot(Long id) {
        return toDTO(get(id));
    }

    @Transactional(readOnly = true)
    CodeSnapshot get(Long id) {
        CodeSnapshot snapshot = snapshotMapper.selectById(id);
        if (snapshot == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "快照不存在");
        }
        return snapshot;
    }

    // ===================== 差异（FR-04-04） =====================

    /** 两个快照之间的文件差异（from → to）。 */
    @Transactional(readOnly = true)
    public List<DiffEntryDto> diff(Long fromId, Long toId) throws IOException, org.eclipse.jgit.api.errors.GitAPIException {
        CodeSnapshot from = get(fromId);
        CodeSnapshot to = get(toId);
        if (!from.getWorkspaceId().equals(to.getWorkspaceId())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "两个快照必须属于同一工作区");
        }
        Workspace ws = workspaceService.getWorkspaceById(from.getWorkspaceId());
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        try (Git git = Git.open(workTree.toFile())) {
            List<DiffEntry> entries = gitService.diffCommits(git,
                    ObjectId.fromString(from.getGitCommit()), ObjectId.fromString(to.getGitCommit()));
            List<DiffEntryDto> result = new ArrayList<>();
            for (DiffEntry e : entries) {
                result.add(new DiffEntryDto(e.getChangeType().name(),
                        e.getNewPath(), e.getOldPath()));
            }
            return result;
        }
    }

    /** 读取快照版本中的文件内容（diff 查看 / 历史回看）。 */
    @Transactional(readOnly = true)
    public String readFileAt(Long snapshotId, String path) throws IOException {
        CodeSnapshot snapshot = get(snapshotId);
        Workspace ws = workspaceService.getWorkspaceById(snapshot.getWorkspaceId());
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        String normalized = WorkspacePathUtils.normalizeAndValidate(path);
        try (Git git = Git.open(workTree.toFile())) {
            byte[] bytes = gitService.readFileAt(git, resolveCommit(git, snapshot.getGitCommit()), normalized);
            if (bytes == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "该快照中不存在文件：" + path);
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /** 快照版本的文件清单（提交代码回看的目录树数据源）。 */
    @Transactional(readOnly = true)
    public List<WorkspaceGitService.TreeFile> listFilesAt(Long snapshotId) throws IOException {
        CodeSnapshot snapshot = get(snapshotId);
        Workspace ws = workspaceService.getWorkspaceById(snapshot.getWorkspaceId());
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        try (Git git = Git.open(workTree.toFile())) {
            return gitService.listFiles(git, resolveCommit(git, snapshot.getGitCommit()));
        }
    }

    /** 从冻结快照读取预览文件，缺失资源按 SPA 规则回退 index.html。 */
    @Transactional(readOnly = true)
    public PreviewFileDTO readPreviewFile(Long snapshotId, String path) throws IOException {
        CodeSnapshot snapshot = get(snapshotId);
        Workspace ws = workspaceService.getWorkspaceById(snapshot.getWorkspaceId());
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        String normalized = WorkspacePathUtils.normalizeAndValidate(path);
        try (Git git = Git.open(workTree.toFile())) {
            RevCommit commit = resolveCommit(git, snapshot.getGitCommit());
            String resolvedPath = normalized.isEmpty() ? "index.html" : normalized;
            byte[] bytes = readPreviewResource(git, commit, resolvedPath);
            if (bytes == null && !normalized.isEmpty()) {
                resolvedPath = "index.html";
                bytes = readPreviewResource(git, commit, resolvedPath);
            }
            return bytes == null ? null : new PreviewFileDTO(resolvedPath, bytes);
        }
    }

    /** 导出冻结快照 zip，调用方无需接触快照或工作区实体。 */
    @Transactional(readOnly = true)
    public byte[] archiveSnapshotZip(Long snapshotId) throws IOException {
        CodeSnapshot snapshot = get(snapshotId);
        Workspace ws = workspaceService.getWorkspaceById(snapshot.getWorkspaceId());
        try {
            return archiveCommit(ws, snapshot.getGitCommit());
        } catch (org.eclipse.jgit.api.errors.GitAPIException e) {
            throw new IOException("归档导出失败：" + e.getMessage(), e);
        }
    }

    private byte[] readPreviewResource(Git git, RevCommit commit, String path) throws IOException {
        if (path.contains("/.") || path.startsWith(".")) {
            return null;
        }
        return gitService.readFileAt(git, commit, path);
    }

    // ===================== 回滚（FR-04-05） =====================

    /**
     * 一键回滚到指定快照；回滚前自动为当前状态打 GUARD 快照。
     *
     * @return 保护快照（前端提示可回到回滚前状态）
     */
    @Transactional
    SnapshotDTO rollback(Long snapshotId) throws IOException, org.eclipse.jgit.api.errors.GitAPIException {
        CodeSnapshot target = get(snapshotId);
        Workspace ws = workspaceService.getWorkspaceById(target.getWorkspaceId());

        // 1) 回滚前保护快照（FR-04-05：回滚前自动为当前状态再打一份快照）
        SnapshotDTO guard = create(ws, CodeSnapshot.TYPE_GUARD, null).snapshot();

        // 2) reset --hard 到目标快照
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        gitService.resetHard(workTree, target.getGitCommit());
        log.info("工作区已回滚 workspace={} target={} guard={}", ws.getNamespace(),
                target.getGitCommit().substring(0, 8), guard.gitCommit().substring(0, 8));
        return guard;
    }

    // ===================== 保留策略（FR-04-06） =====================

    /** 裁剪 AUTO/GUARD 元数据，仅保留最近 N 条；MANUAL/SUBMIT 全保留。 */
    @Transactional
    void pruneRetention(Workspace ws) {
        int retain = snapshotProperties.getAutoRetainCount();
        if (retain < 0) {
            throw new IllegalStateException("快照保留数量不能为负数");
        }
        long removed = 0;
        while (true) {
            List<CodeSnapshot> expired = snapshotMapper.selectPage(new Page<>(1, 100),
                            new QueryWrapper<CodeSnapshot>()
                                    .eq("workspace_id", ws.getId())
                                    .in("type", CodeSnapshot.TYPE_AUTO, CodeSnapshot.TYPE_GUARD)
                                    .orderByDesc("created_at", "id"))
                    .getRecords().stream().skip(retain).toList();
            if (expired.isEmpty()) {
                break;
            }
            snapshotMapper.deleteByIds(expired.stream().map(CodeSnapshot::getId).toList());
            removed += expired.size();
        }
        if (removed > 0) {
            log.debug("快照保留策略裁剪 workspace={} removed={}", ws.getNamespace(), removed);
        }
    }

    // ===================== 内部 =====================

    /** 从 commit 打包 zip（归档重试用：以快照 commit 为准，不受工作区前移影响）。 */
    byte[] archiveCommit(Workspace ws, String commitId) throws IOException, org.eclipse.jgit.api.errors.GitAPIException {
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        try (Git git = Git.open(workTree.toFile())) {
            RevCommit commit = resolveCommit(git, commitId);
            git.archive().setTree(commit.getTree()).setFormat("zip")
                    .setOutputStream(buffer).call();
        }
        return buffer.toByteArray();
    }

    public RevCommit resolveCommit(Git git, String commitId) throws IOException {
        try (Repository repo = git.getRepository(); RevWalk walk = new RevWalk(repo)) {
            ObjectId id = repo.resolve(commitId);
            return walk.parseCommit(id);
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return "unknown";
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
