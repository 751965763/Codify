package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.SnapshotArchiveDTO;
import io.github.kevin.codify.web.dto.req.SnapshotCreateRequest;
import io.github.kevin.codify.web.dto.resp.SnapshotCreateResultDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileContentDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotRollbackDTO;
import io.github.kevin.codify.web.dto.resp.GiteaRepositoryDTO;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SnapshotFacadeServiceImpl implements SnapshotFacadeService {

    private final SnapshotService snapshotService;
    private final WorkspaceService workspaceService;
    private final SnapshotArchiveService archiveService;
    private final CourseService courseService;
    private final GiteaService giteaService;
    private final ApplicationEventPublisher eventPublisher;

    record ManualSnapshotPushEvent(Workspace workspace, Path workTree, String gitCommit) {
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<SnapshotDTO> page(Long workspaceId, long current, long size) {
        assertSnapshotScope(workspaceId);
        return snapshotService.page(workspaceId, current, size);
    }

    @Override
    @Transactional
    public SnapshotCreateResultDTO create(SnapshotCreateRequest request) {
        Workspace workspace = workspaceService.getOwned(request.getWorkspaceId(), StpUtil.getLoginIdAsLong());
        try {
            SnapshotService.CreateResult result = snapshotService.create(
                    workspace, CodeSnapshot.TYPE_MANUAL, request.getLabel());
            eventPublisher.publishEvent(new ManualSnapshotPushEvent(
                    workspace, workspaceService.workspaceRoot().resolve(workspace.getNamespace()),
                    result.snapshot().gitCommit()));
            return new SnapshotCreateResultDTO(result.snapshot(), result.trimmed());
        } catch (Exception e) {
            throw failure("快照创建失败：", e);
        }
    }

    @Override
    public List<SnapshotService.DiffEntryDto> diff(Long id, Long targetId) {
        assertSnapshotScope(snapshotService.getSnapshot(id).workspaceId());
        assertSnapshotScope(snapshotService.getSnapshot(targetId).workspaceId());
        try {
            return snapshotService.diff(id, targetId);
        } catch (Exception e) {
            throw failure("差异计算失败：", e);
        }
    }

    @Override
    public SnapshotFileContentDTO readFileAt(Long id, String path) {
        assertSnapshotScope(snapshotService.getSnapshot(id).workspaceId());
        try {
            return new SnapshotFileContentDTO(path, snapshotService.readFileAt(id, path));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw failure("读取快照文件失败：", e);
        }
    }

    @Override
    public List<SnapshotFileDTO> listFilesAt(Long id) {
        SnapshotDTO snapshot = snapshotService.getSnapshot(id);
        assertSnapshotScope(snapshot.workspaceId());
        try {
            return snapshotService.listFilesAt(id).stream()
                    .map(file -> new SnapshotFileDTO(file.path(), file.size())).toList();
        } catch (Exception e) {
            throw failure("读取快照文件列表失败：", e);
        }
    }

    @Override
    @Transactional
    public SnapshotRollbackDTO rollback(Long id) {
        SnapshotDTO target = snapshotService.getSnapshot(id);
        workspaceService.getOwnedRef(target.workspaceId(), StpUtil.getLoginIdAsLong());
        try {
            SnapshotDTO guard = snapshotService.rollback(id);
            return new SnapshotRollbackDTO(guard.id(), guard.gitCommit(),
                    "已回滚到快照 #" + target.id() + "；回滚前状态已保存为快照 #" + guard.id());
        } catch (Exception e) {
            throw failure("回滚失败：", e);
        }
    }

    @Override
    public SnapshotArchiveDTO archive(Long id) {
        SnapshotDTO snapshot = snapshotService.getSnapshot(id);
        assertSnapshotScope(snapshot.workspaceId());
        if (snapshot.storageKey() == null) {
            throw new BusinessException(ApiCode.NOT_FOUND,
                    "该快照无归档包（AUTO 快照走 git 历史，无 zip）");
        }
        try (InputStream in = archiveService.download(snapshot.storageKey())) {
            return new SnapshotArchiveDTO(in.readAllBytes(),
                    "snapshot-" + snapshot.id() + "-" + snapshot.type() + ".zip");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw failure("归档下载失败：", e);
        }
    }

    @Override
    public GiteaRepositoryDTO giteaRepository(Long workspaceId) {
        assertSnapshotScope(workspaceId);
        if (!giteaService.isEnabled()) {
            return null;
        }
        WorkspaceService.WorkspaceRef workspace = workspaceService.getWorkspaceRefById(workspaceId);
        GiteaService.RepositoryInfo repository = giteaService.repository(workspace.courseId());
        return new GiteaRepositoryDTO(repository.organization(), repository.repository(), repository.webUrl());
    }

    private void assertSnapshotScope(Long workspaceId) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (StpUtil.hasRole("super-admin")) {
            return;
        }
        WorkspaceService.WorkspaceRef workspace = workspaceService.getWorkspaceRefById(workspaceId);
        if (workspace.userId().equals(userId)) {
            return;
        }
        if (StpUtil.hasRole("teacher")) {
            try {
                courseService.assertCourseManageable(workspace.courseId());
                return;
            } catch (Exception ignored) {
                // 未任课教师按访问范围拒绝。
            }
        }
        throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该工作区快照");
    }

    private BusinessException failure(String prefix, Exception error) {
        return new BusinessException(ApiCode.INTERNAL, prefix + error.getMessage());
    }
}
