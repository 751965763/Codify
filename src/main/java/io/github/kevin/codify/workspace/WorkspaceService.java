package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduCourse;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.projection.WorkspaceManageRow;
import io.github.kevin.codify.service.CourseTemplateService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 工作区服务（FR-02-01 命名空间初始化 / FR-02-02 目录强隔离 / FR-02-10 活跃时间）。
 *
 * <p>命名空间 = c{courseId}-u{userId}（SRS 术语表：课程编号加用户编号）；
 * 目录独立于预览域发布；重复进入不覆盖已有代码。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkspaceService {

    /** 跨服务使用的工作区投影，不暴露持久化实体。 */
    public record WorkspaceRef(Long id, Long userId, Long courseId, String namespace) {
    }

    private final WorkspaceMapper workspaceMapper;
    private final EduCourseMapper courseMapper;
    private final io.github.kevin.codify.mapper.EduEnrollmentMapper enrollmentMapper;
    private final io.github.kevin.codify.mapper.EduTeacherCourseMapper teacherCourseMapper;
    private final WorkspaceProperties workspaceProperties;
    private final PreviewProperties previewProperties;
    private final WorkspaceTemplateBackfillService templateBackfillService;
    private final WorkspacePreviewBackfillService previewBackfillService;
    private final CourseTemplateService courseTemplateService;

    /**
     * 课程数据范围校验（SRS 权限矩阵）：学生须已选课、教师须任课、超管放行。
     */
    @Transactional(readOnly = true)
    public void assertCourseAccess(Long courseId, Long userId) {
        EduCourse course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "课程不存在");
        }
        if (cn.dev33.satoken.stp.StpUtil.hasRole("super-admin")) {
            return;
        }
        if (cn.dev33.satoken.stp.StpUtil.hasRole("teacher")
                && teacherCourseMapper.selectCount(new QueryWrapper<io.github.kevin.codify.entity.EduTeacherCourse>()
                        .eq("course_id", courseId).eq("user_id", userId)) > 0) {
            return;
        }
        if (cn.dev33.satoken.stp.StpUtil.hasRole("student")
                && enrollmentMapper.selectCount(new QueryWrapper<io.github.kevin.codify.entity.EduEnrollment>()
                        .eq("course_id", courseId).eq("user_id", userId)) > 0) {
            return;
        }
        throw new BusinessException(ApiCode.FORBIDDEN, "未加入该课程，无法进入实验");
    }

    /**
     * 课程下全部工作区投影（用于课程仓库同步，避免调用方直接访问 Mapper）。
     */
    @Transactional(readOnly = true)
    public List<WorkspaceRef> listByCourse(Long courseId) {
        return workspaceMapper.selectList(new QueryWrapper<Workspace>()
                        .eq("course_id", courseId)
                        .orderByAsc("user_id"))
                .stream()
                .map(ws -> new WorkspaceRef(ws.getId(), ws.getUserId(), ws.getCourseId(), ws.getNamespace()))
                .toList();
    }

    /**
     * 管理端：课程下工作区列表（含学生与提交计数）。调用方须先完成课程管理权限校验。
     */
    @Transactional(readOnly = true)
    public List<WorkspaceManageRow> listForManage(Long courseId) {
        return workspaceMapper.selectManageRows(courseId);
    }

    /**
     * 管理端：删除单个工作区的运行目录与工作区记录。
     *
     * <p>仅清理工作区运行态：磁盘目录、浏览器错误采集、编辑会话与 ws_workspace 行。
     * 作业提交、代码快照、附件与成绩作为教学档案保留（提交按 student_id/assignment 关联，
     * 不依赖工作区行）；已同步到课程 Git 裸仓的分支与提交不受影响。学生再次进入时会
     * 按课程模板重新初始化工作区。
     *
     * @return 删除前该工作区的作业提交数（供审计日志）
     */
    @Transactional
    public long deleteForManage(Long courseId, Long workspaceId) {
        Workspace ws = workspaceMapper.selectById(workspaceId);
        if (ws == null || !courseId.equals(ws.getCourseId())) {
            throw new BusinessException(ApiCode.NOT_FOUND, "工作区不存在或不属于该课程");
        }
        long submissionCount = workspaceMapper.countSubmissions(workspaceId);
        deleteWorkspaceDirectory(ws);
        workspaceMapper.deleteBrowserErrors(workspaceId);
        workspaceMapper.deleteSessions(workspaceId);
        workspaceMapper.deleteById(workspaceId);
        log.info("管理端删除工作区 course={} workspace={} namespace={} submissions={}",
                courseId, workspaceId, ws.getNamespace(), submissionCount);
        return submissionCount;
    }

    /**
     * 管理端：清空课程下全部工作区，返回删除数量。调用方须先完成课程管理权限校验。
     */
    @Transactional
    public int clearForManage(Long courseId) {
        List<Workspace> all = workspaceMapper.selectList(
                new QueryWrapper<Workspace>().eq("course_id", courseId));
        for (Workspace ws : all) {
            deleteForManage(courseId, ws.getId());
        }
        return all.size();
    }

    /** 递归删除工作区目录；命名空间与真实路径均须位于工作区根内，删除符号链接不跟随目标。 */
    private void deleteWorkspaceDirectory(Workspace ws) {
        String namespace = WorkspacePathUtils.validateNamespace(ws.getNamespace());
        Path base = workspaceRoot();
        Path root = WorkspacePathUtils.ensureInside(base, base.resolve(namespace));
        if (!Files.exists(root)) {
            return;
        }
        try (var walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException | UncheckedIOException e) {
            throw new BusinessException(ApiCode.INTERNAL,
                    "删除工作区文件失败：" + e.getMessage());
        }
    }

    /**
     * 创建或获取当前用户在某课程的工作区（幂等；首次填充课程模板，重复进入不覆盖）。
     *
     * @param userId 当前学生用户
     * @param courseId 课程 ID；学生必须已选课、教师必须任课（数据范围在 Controller 校验）
     */
    @Transactional
    public WorkspaceRef getOrCreateRef(Long userId, Long courseId) {
        return toRef(getOrCreate(userId, courseId));
    }

    @Transactional
    Workspace getOrCreate(Long userId, Long courseId) {
        EduCourse course = courseMapper.selectById(courseId);
        if (course == null || course.getStatus() == null || course.getStatus() == 0) {
            throw new BusinessException(ApiCode.NOT_FOUND, "课程不存在或已归档");
        }

        Workspace existing = workspaceMapper.selectOne(new QueryWrapper<Workspace>()
                .eq("user_id", userId)
                .eq("course_id", courseId));
        if (existing != null) {
            // 目录缺失时补建（DB 记录与文件系统分离，如从宿主机目录迁移到容器卷）
            ensureWorkspaceDir(existing, course);
            touch(existing);
            return existing;
        }

        String namespace = WorkspacePathUtils.validateNamespace(
                "c" + courseId + "-u" + userId);
        Workspace ws = new Workspace();
        ws.setUserId(userId);
        ws.setCourseId(courseId);
        ws.setNamespace(namespace);
        ws.setDirPath(namespace);
        ws.setRuntimeMode("static");
        ws.setSizeBytes(0L);
        ws.setLastActiveAt(LocalDateTime.now());
        ws.setPreviewDomain(buildPreviewUrl(namespace));
        workspaceMapper.insert(ws);

        ensureWorkspaceDir(ws, course);
        return ws;
    }

    @Transactional(readOnly = true)
    public String cdnAllowlist(Long workspaceId) {
        Workspace workspace = workspaceMapper.selectById(workspaceId);
        if (workspace == null) {
            return null;
        }
        EduCourse course = courseMapper.selectById(workspace.getCourseId());
        return course == null ? null : course.getCdnAllowlist();
    }

    @Transactional(readOnly = true)
    public String previewContentSecurityPolicy(String namespace) {
        Workspace workspace = workspaceMapper.selectOne(new QueryWrapper<Workspace>()
                .eq("namespace", WorkspacePathUtils.validateNamespace(namespace)));
        if (workspace == null) {
            return PreviewCspPolicy.contentSecurityPolicy(null);
        }
        EduCourse course = courseMapper.selectById(workspace.getCourseId());
        return PreviewCspPolicy.contentSecurityPolicy(course == null ? null : course.getCdnAllowlist());
    }

    /** 初始化工作区目录并填充课程模板（仅目录缺失时；已存在不覆盖，FR-02-01）。 */
    private void ensureWorkspaceDir(Workspace ws, EduCourse course) {
        String namespace = WorkspacePathUtils.validateNamespace(ws.getNamespace());
        Path base = workspaceRoot();
        Path root = WorkspacePathUtils.ensureInside(base, base.resolve(namespace));
        try {
            if (Files.exists(root)) {
                return;
            }
            Files.createDirectories(root);
            List<CourseTemplateService.SeedFile> seeds = courseTemplateService.seedFiles(course.getId());
            if (seeds.isEmpty()) {
                Map<String, String> templates =
                        CourseTemplates.files(course.getTemplateType(), course.getName(), course.getCdnAllowlist());
                for (Map.Entry<String, String> entry : templates.entrySet()) {
                    writeSeed(root, entry.getKey(), entry.getValue().getBytes(StandardCharsets.UTF_8));
                }
                log.info("工作区已初始化：{}（课程 {}，内置模板 {}）",
                        ws.getNamespace(), course.getName(), course.getTemplateType());
                return;
            }
            for (CourseTemplateService.SeedFile seed : seeds) {
                writeSeed(root, seed.path(), seed.content());
            }
            log.info("工作区已初始化：{}（课程 {}，课程案例模板 {} 个文件）",
                    ws.getNamespace(), course.getName(), seeds.size());
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "工作区目录初始化失败：" + e.getMessage());
        }
    }

    /** CREATE_NEW：模板文件永不覆盖已存在的同名文件，目录内重复路径也只写首个。 */
    private void writeSeed(Path root, String relativePath, byte[] content) throws IOException {
        Path target = WorkspacePathUtils.ensureInside(root, root.resolve(relativePath));
        Files.createDirectories(target.getParent());
        Files.write(target, content, StandardOpenOption.CREATE_NEW);
    }

    /**
     * 历史工作区模板回填（启动时执行，幂等）。
     *
     * <p>旧版所有课程共用同一份默认模板，导致不同课程首次进入时预览页面完全一致。
     * 这里只替换旧版默认 title / 首屏文案，学生已修改的内容不会命中，因而不会被覆盖。
     */
    public void backfillLegacyTemplateTitles() {
        templateBackfillService.backfill();
    }

    /**
     * 回填历史工作区的预览地址（启动时执行，幂等）。
     *
     * <p>preview_domain 是创建时写入数据库的静态字段，部署域名变更（例如从
     * *.preview.localhost 切到 sslip.io 或正式域名）后旧记录仍指向旧地址，
     * 学生浏览器的预览 iframe 会直接打不开，这里按当前模板重算并回写。
     */
    public void backfillPreviewDomains() {
        long changed = 0;
        long afterId = 0;
        while (true) {
            WorkspacePreviewBackfillService.Result result = previewBackfillService.backfillBatch(afterId);
            changed += result.changed();
            if (result.finished()) {
                break;
            }
            afterId = result.nextId();
        }
        if (changed > 0) {
            log.info("已回填 {} 个工作区的预览地址", changed);
        }
    }

    /** 按 ID 取工作区投影；userId 非空时校验归属。 */
    @Transactional(readOnly = true)
    public WorkspaceRef getOwnedRef(Long workspaceId, Long userId) {
        return toRef(getOwned(workspaceId, userId));
    }

    /** 按 ID 取工作区；userId 非空时校验归属（FR-02-02 不得访问他人工作区）。 */
    @Transactional(readOnly = true)
    Workspace getOwned(Long workspaceId, Long userId) {
        Workspace ws = workspaceMapper.selectById(workspaceId);
        if (ws == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "工作区不存在");
        }
        if (userId != null && !ws.getUserId().equals(userId)) {
            // 记入审计由上层完成；这里直接拒绝（AC-09 语义）
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问他人工作区");
        }
        return ws;
    }

    /** 仅按 ID 取工作区投影，不做归属校验。 */
    @Transactional(readOnly = true)
    public WorkspaceRef getWorkspaceRefById(Long workspaceId) {
        return toRef(getWorkspaceById(workspaceId));
    }

    /** 仅按 ID 取工作区（内部服务用，不做归属校验）。 */
    @Transactional(readOnly = true)
    Workspace getWorkspaceById(Long workspaceId) {
        Workspace ws = workspaceMapper.selectById(workspaceId);
        if (ws == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "工作区不存在");
        }
        return ws;
    }

    private static WorkspaceRef toRef(Workspace workspace) {
        return new WorkspaceRef(workspace.getId(), workspace.getUserId(),
                workspace.getCourseId(), workspace.getNamespace());
    }

    /** 工作区根目录（确保存在）。 */
    public Path workspaceRoot() {
        Path root = Path.of(workspaceProperties.getBaseDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "工作区根目录创建失败：" + e.getMessage());
        }
        return root;
    }

    /** 更新最近活跃时间（FR-02-10 秒级恢复依据）。 */
    @Transactional
    public void touch(Long workspaceId) {
        touch(getWorkspaceById(workspaceId));
    }

    @Transactional
    void touch(Workspace ws) {
        ws.setLastActiveAt(LocalDateTime.now());
        workspaceMapper.updateById(ws);
    }

    /** 由 URL 模板生成预览地址（FR-02-06 独立源）。 */
    public String buildPreviewUrl(String namespace) {
        return previewProperties.getUrlTemplate().replace("{namespace}", namespace);
    }

    /** 课程 IDE 模式：MONACO（默认）/ CODE_SERVER。 */
    @Transactional(readOnly = true)
    public String ideMode(Long courseId) {
        EduCourse course = courseMapper.selectById(courseId);
        return course == null || course.getIdeMode() == null
                ? EduCourse.IDE_MONACO : course.getIdeMode();
    }
}
