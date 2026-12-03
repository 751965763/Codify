package io.github.kevin.codify.workspace;

import io.github.kevin.codify.web.dto.resp.WorkspaceArchiveDTO;
import io.github.kevin.codify.web.dto.resp.WorkspaceDTO;
import io.github.kevin.codify.web.dto.resp.WorkspaceIdeDTO;
import io.github.kevin.codify.web.dto.resp.WorkspacePreviewDTO;

/** Authorized DTO boundary for workspace operations. */
public interface WorkspaceFacadeService {
    WorkspaceDTO create(Long courseId);

    WorkspaceDTO info(Long id);

    /** 幂等播种作业 / 上机题模板到工作区子目录，返回带活动入口路径的工作区信息。 */
    WorkspaceDTO applyTaskTemplate(Long workspaceId, String ownerType, Long ownerId);

    WorkspaceFileService.TreeNode tree(Long id);

    WorkspaceFileService.FileContent read(Long id, String path);

    WorkspaceFileService.WriteResult write(Long id, String path, String content, boolean overwrite,
                                           String expectedUpdatedAt);

    void mkdir(Long id, String path);

    void rename(Long id, String from, String to);

    void upload(Long id, String path, byte[] content) throws java.io.IOException;

    void delete(Long id, String path);

    WorkspacePreviewDTO preview(Long id);

    WorkspacePublishService.PublishResult publish(Long id);

    WorkspaceIdeDTO ide(Long id);

    void ideHeartbeat(Long id);

    void ideRelease(Long id);

    WorkspaceArchiveDTO export(Long id) throws java.io.IOException;

    int importZip(Long id, boolean overwrite, byte[] content) throws java.io.IOException;
}
