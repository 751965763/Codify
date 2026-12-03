package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.EduCourse;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.ide.IdeProperties;
import io.github.kevin.codify.ide.IdeSessionService;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.service.CourseTemplateService;
import io.github.kevin.codify.service.TaskTemplateService;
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
import java.nio.file.StandardOpenOption;
import java.util.List;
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
    private final CourseTemplateService courseTemplateService;
    private final TaskTemplateService taskTemplateService;
    private final EduAssignmentMapper assignmentMapper;
    private final ExamQuestionMapper examQuestionMapper;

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
    @Transactional
    public WorkspaceDTO applyTaskTemplate(Long workspaceId, String ownerType, Long ownerId) {
        Long userId = StpUtil.getLoginIdAsLong();
        Workspace workspace = workspaceService.getOwned(workspaceId,
                StpUtil.hasRole("super-admin") ? null : userId);
        workspaceService.assertCourseAccess(workspace.getCourseId(), userId);
        validateActivity(ownerType, ownerId, workspace.getCourseId());

        List<TaskTemplateService.SeedFile> seeds = taskTemplateService.seedFiles(ownerType, ownerId);
        if (seeds.isEmpty()) {
            return toDTO(workspace);
        }

        String subdir = TaskTemplateService.OWNER_ASSIGNMENT.equals(ownerType)
                ? "assignments/a" + ownerId : "practices/q" + ownerId;
        Path base = workspaceService.workspaceRoot();
        Path workspaceDir = WorkspacePathUtils.ensureInside(base,
                base.resolve(WorkspacePathUtils.validateNamespace(workspace.getNamespace())));
        for (TaskTemplateService.SeedFile seed : seeds) {
            String relative = WorkspacePathUtils.normalizeAndValidate(subdir + "/" + seed.path());
            Path target = WorkspacePathUtils.ensureInside(workspaceDir, workspaceDir.resolve(relative));
            try {
                Files.createDirectories(target.getParent());
                // 幂等：已有学生代码绝不覆盖；并发播种时另一方先写入也视为成功。
                Files.write(target, seed.content(), StandardOpenOption.CREATE_NEW);
            } catch (IOException e) {
                if (!Files.exists(target)) {
                    throw new BusinessException(ApiCode.INTERNAL, "模板播种失败：" + e.getMessage());
                }
            }
        }
        workspaceService.touch(workspace.getId());
        return toDTO(workspace, activityEntryIfExists(workspace, workspaceDir, subdir, ownerType, ownerId));
    }

    /** ASSIGNMENT 校验归属课程一致；QUESTION 仅确认题目存在，不强制课程关联。 */
    private void validateActivity(String ownerType, Long ownerId, Long courseId) {
        if (ownerId == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "模板对象 ID 不能为空");
        }
        if (TaskTemplateService.OWNER_ASSIGNMENT.equals(ownerType)) {
            EduAssignment assignment = assignmentMapper.selectById(ownerId);
            if (assignment == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "作业不存在");
            }
            if (!courseId.equals(assignment.getCourseId())) {
                throw new BusinessException(ApiCode.FORBIDDEN, "作业不属于该工作区课程");
            }
        } else if (TaskTemplateService.OWNER_QUESTION.equals(ownerType)) {
            if (examQuestionMapper.selectById(ownerId) == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在");
            }
        } else {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "模板对象类型非法：" + ownerType);
        }
    }

    /** 活动模板子目录入口真实存在时优先返回，否则回退课程模板入口。 */
    private String activityEntryIfExists(Workspace workspace, Path workspaceDir, String subdir,
                                         String ownerType, Long ownerId) {
        String entry = taskTemplateService.entryPathOf(ownerType, ownerId);
        if (entry == null || entry.isBlank()) {
            return null;
        }
        try {
            String relative = WorkspacePathUtils.normalizeAndValidate(subdir + "/" + entry);
            Path target = WorkspacePathUtils.ensureInside(workspaceDir, workspaceDir.resolve(relative));
            return Files.isRegularFile(target) ? relative : null;
        } catch (BusinessException e) {
            return null;
        }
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
    public WorkspaceFileService.WriteResult write(Long id, String path, String content, boolean overwrite,
                                                  String expectedUpdatedAt) {
        Long userId = StpUtil.getLoginIdAsLong();
        Workspace workspace = workspaceService.getOwned(id, userId);
        workspaceService.assertCourseAccess(workspace.getCourseId(), userId);
        WorkspaceFileService.WriteResult result =
                fileService.write(workspace, path, content, overwrite, expectedUpdatedAt, userId);
        workspaceService.touch(workspace.getId());
        return result;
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
        return toDTO(workspace, null);
    }

    private WorkspaceDTO toDTO(Workspace workspace, String preferredEntry) {
        String entry = preferredEntry != null ? preferredEntry : entryPathIfExists(workspace);
        return new WorkspaceDTO(workspace.getCourseId(),
                workspace.getLastActiveAt() == null ? null : workspace.getLastActiveAt().toString(),
                workspace.getNamespace(), workspace.getPreviewDomain(), workspace.getRuntimeMode(),
                workspaceService.ideMode(workspace.getCourseId()), workspace.getSizeBytes(), workspace.getId(),
                entry);
    }

    /**
     * 仅当模板入口文件在该学生工作区真实存在时透传相对路径。
     *
     * <p>老工作区在模板更新前已用 {@code CREATE_NEW} 建好、不会被覆盖；若模板换了入口文件而老工作区
     * 没有该文件，前端会打开一个不存在的文件。这里按 namespace 定位工作区目录，用
     * {@link WorkspacePathUtils} 校验 namespace 与相对路径（禁止穿越、符号链接越界），文件不存在或
     * 路径非法一律返回 null。只回传相对路径字符串，不暴露模板内容。
     */
    private String entryPathIfExists(Workspace workspace) {
        String entry = courseTemplateService.entryPathOfCourse(workspace.getCourseId());
        if (entry == null || entry.isBlank()) {
            return null;
        }
        try {
            String relative = WorkspacePathUtils.normalizeAndValidate(entry);
            if (relative.isEmpty()) {
                return null;
            }
            Path base = workspaceService.workspaceRoot();
            Path workspaceDir = WorkspacePathUtils.ensureInside(base,
                    base.resolve(WorkspacePathUtils.validateNamespace(workspace.getNamespace())));
            Path target = WorkspacePathUtils.ensureInside(workspaceDir, workspaceDir.resolve(relative));
            return Files.isRegularFile(target) ? relative : null;
        } catch (BusinessException e) {
            // 非法入口路径或越界：不向前端暴露
            return null;
        }
    }
}
