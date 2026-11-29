package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.entity.EduCourse;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.ide.IdeProperties;
import io.github.kevin.codify.ide.IdeSessionService;
import io.github.kevin.codify.web.dto.resp.WorkspaceArchiveDTO;
import io.github.kevin.codify.web.dto.resp.WorkspaceDTO;
import io.github.kevin.codify.web.dto.resp.WorkspaceIdeDTO;
import io.github.kevin.codify.web.dto.resp.WorkspacePreviewDTO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkspaceFacadeServiceImpl implements WorkspaceFacadeService {

    private final WorkspaceService workspaceService;
    private final WorkspaceFileService fileService;
    private final SnapshotArchiveService archiveService;
    private final WorkspacePublishService publishService;
    private final IdeProperties ideProperties;
    private final IdeSessionService ideSessionService;

    @Override
    @Transactional
    public WorkspaceDTO create(Long courseId) {
        Long userId = StpUtil.getLoginIdAsLong();
        workspaceService.assertCourseAccess(courseId, userId);
        return toDTO(workspaceService.getOrCreate(userId, courseId));
    }

    @Override
    public WorkspaceDTO info(Long id) {
        return toDTO(owned(id));
    }

    @Override
    public WorkspaceFileService.TreeNode tree(Long id) {
        Workspace workspace = owned(id);
        workspaceService.touch(workspace.getId());
        return fileService.tree(workspace);
    }

    @Override
    public WorkspaceFileService.FileContent read(Long id, String path) {
        return fileService.read(owned(id), path);
    }

    @Override
    public void write(Long id, String path, String content, boolean overwrite) {
        Long userId = StpUtil.getLoginIdAsLong();
        Workspace workspace = workspaceService.getOwned(id, userId);
        fileService.write(workspace, path, content, overwrite, userId);
        workspaceService.touch(workspace.getId());
    }

    @Override
    public void mkdir(Long id, String path) {
        Workspace workspace = owned(id);
        fileService.mkdir(workspace, path);
        workspaceService.touch(workspace.getId());
    }

    @Override
    public void rename(Long id, String from, String to) {
        Workspace workspace = owned(id);
        fileService.rename(workspace, from, to);
        workspaceService.touch(workspace.getId());
    }

    @Override
    public void upload(Long id, String path, byte[] content) throws IOException {
        fileService.upload(owned(id), path, content);
    }

    @Override
    @Transactional
    public void delete(Long id, String path) {
        Workspace workspace = owned(id);
        fileService.delete(workspace, path);
        workspaceService.touch(workspace.getId());
    }

    @Override
    public WorkspacePreviewDTO preview(Long id) {
        Workspace workspace = owned(id);
        workspaceService.touch(workspace.getId());
        return new WorkspacePreviewDTO(workspaceService.buildPreviewUrl(workspace.getNamespace()),
                "allow-scripts allow-forms allow-modals allow-popups");
    }

    @Override
    public WorkspacePublishService.PublishResult publish(Long id) {
        return publishService.publish(owned(id));
    }

    @Override
    public WorkspaceIdeDTO ide(Long id) {
        Workspace workspace = owned(id);
        String mode = workspaceService.ideMode(workspace.getCourseId());
        if (!ideProperties.isEnabled() || !EduCourse.IDE_CODE_SERVER.equals(mode)) {
            return new WorkspaceIdeDTO(EduCourse.IDE_MONACO, null, ideProperties.getHeartbeatSeconds());
        }
        ideSessionService.ensure(workspace.getNamespace());
        workspaceService.touch(workspace.getId());
        return new WorkspaceIdeDTO(mode, ideSessionService.buildAccessUrl(workspace.getNamespace()),
                ideProperties.getHeartbeatSeconds());
    }

    @Override
    public void ideHeartbeat(Long id) {
        Workspace workspace = workspaceService.getOwned(id, StpUtil.getLoginIdAsLong());
        ideSessionService.touch(workspace.getNamespace());
        workspaceService.touch(workspace.getId());
    }

    @Override
    public void ideRelease(Long id) {
        Workspace workspace = workspaceService.getOwned(id, StpUtil.getLoginIdAsLong());
        ideSessionService.release(workspace.getNamespace());
    }

    @Override
    public WorkspaceArchiveDTO export(Long id) throws IOException {
        Workspace workspace = workspaceService.getOwned(id, StpUtil.getLoginIdAsLong());
        Path root = workspaceService.workspaceRoot().resolve(workspace.getNamespace());
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            boolean hasVendoredVue = false;
            boolean vueProject = false;
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path path : walk.filter(Files::isRegularFile).toList()) {
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    if (relative.startsWith(".git/") || relative.contains("/.git/")) {
                        continue;
                    }
                    if (relative.equals("vendor/vue.global.prod.js")) {
                        hasVendoredVue = true;
                    }
                    if (relative.equals("cdn-loader.js")) {
                        vueProject = Files.readString(path, StandardCharsets.UTF_8).contains("vue");
                    }
                    zip.putNextEntry(new ZipEntry(relative));
                    zip.write(Files.readAllBytes(path));
                    zip.closeEntry();
                }
            }
            if (vueProject && !hasVendoredVue) {
                zip.putNextEntry(new ZipEntry("vendor/vue.global.prod.js"));
                try (InputStream in = new ClassPathResource("vendor/vue.global.prod.js").getInputStream()) {
                    in.transferTo(zip);
                }
                zip.closeEntry();
            }
        }
        return new WorkspaceArchiveDTO(buffer.toByteArray(), workspace.getNamespace() + "-export.zip");
    }

    @Override
    public int importZip(Long id, boolean overwrite, byte[] content) throws IOException {
        Workspace workspace = workspaceService.getOwned(id, StpUtil.getLoginIdAsLong());
        return archiveService.importZip(workspace,
                workspaceService.workspaceRoot().resolve(workspace.getNamespace()), content, overwrite);
    }

    private Workspace owned(Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        return workspaceService.getOwned(id, StpUtil.hasRole("super-admin") ? null : userId);
    }

    private WorkspaceDTO toDTO(Workspace workspace) {
        return new WorkspaceDTO(workspace.getCourseId(),
                workspace.getLastActiveAt() == null ? null : workspace.getLastActiveAt().toString(),
                workspace.getNamespace(), workspace.getPreviewDomain(), workspace.getRuntimeMode(),
                workspaceService.ideMode(workspace.getCourseId()), workspace.getSizeBytes(), workspace.getId());
    }
}
