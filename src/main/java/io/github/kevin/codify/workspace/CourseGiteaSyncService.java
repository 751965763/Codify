package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.web.dto.resp.CourseGiteaBranchDTO;
import io.github.kevin.codify.web.dto.resp.CourseGiteaRepositoryDTO;
import io.github.kevin.codify.web.dto.resp.CourseGiteaSyncResultDTO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.springframework.stereotype.Service;

/**
 * 课程版本库视图与手动同步（课程详情「版本库」页签）。
 *
 * <p>课程与 Gitea 仓库为推导式 1:1 映射：组织 {@code codify-c{courseId}}、
 * 仓库 {@code course-{courseId}}，不落映射表，避免双份真相。
 * 同步 = 对课程下每个工作区做 ensureRepo + HEAD 推送到分支
 * {@code workspace-u{userId}}，幂等可重复执行。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CourseGiteaSyncService {

    private final GiteaService giteaService;
    private final WorkspaceGitService gitService;
    private final WorkspaceService workspaceService;
    private final WorkspaceMapper workspaceMapper;

    /** 课程仓库信息；Gitea 未启用时 enabled=false 且其余字段为空。 */
    public CourseGiteaRepositoryDTO repository(Long courseId) {
        if (!giteaService.isEnabled()) {
            return new CourseGiteaRepositoryDTO(false, "", "", "", 0);
        }
        GiteaService.RepositoryInfo repo = giteaService.repository(courseId);
        int branchCount;
        try {
            branchCount = giteaService.listBranches(courseId).size();
        } catch (Exception e) {
            // 仓库尚未创建（首次进入页签）时分支数按 0 展示，不阻塞页面
            log.debug("读取课程分支数失败 courseId={}: {}", courseId, e.getMessage());
            branchCount = 0;
        }
        return new CourseGiteaRepositoryDTO(true, repo.organization(), repo.repository(),
                repo.webUrl(), branchCount);
    }

    /** 课程下全部学生分支（workspace-u{userId}）。 */
    public List<CourseGiteaBranchDTO> branches(Long courseId) throws Exception {
        if (!giteaService.isEnabled()) {
            return List.of();
        }
        GiteaService.RepositoryInfo repo = giteaService.repository(courseId);
        List<CourseGiteaBranchDTO> branches = new ArrayList<>();
        for (GiteaService.BranchInfo branch : giteaService.listBranches(courseId)) {
            branches.add(new CourseGiteaBranchDTO(branch.name(), branch.commitId(),
                    branch.message(), branch.committedAt(),
                    repo.webUrl() + "/src/branch/" + branch.name()));
        }
        return branches;
    }

    /**
     * 手动同步：把课程下每个学生工作区当前状态推到 Gitea 对应分支。
     * 幂等（无变更时 push 同一 commit），单个工作区失败不阻断其余。
     */
    public CourseGiteaSyncResultDTO syncCourse(Long courseId) throws Exception {
        GiteaService.RepositoryInfo repo = giteaService.ensureRepository(courseId);
        if (repo == null) {
            throw new IllegalStateException("Gitea 集成未启用");
        }
        List<Workspace> workspaces = workspaceMapper.selectList(
                new QueryWrapper<Workspace>().eq("course_id", courseId));
        int synced = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (Workspace ws : workspaces) {
            String branch = "workspace-u" + ws.getUserId();
            try {
                Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
                if (!Files.isDirectory(workTree)) {
                    continue;
                }
                gitService.ensureRepo(workTree);
                String head = gitService.headCommitId(workTree);
                if (head == null) {
                    gitService.commitAll(workTree, "初始提交：课程模板");
                    head = gitService.headCommitId(workTree);
                }
                giteaService.pushSubmission(workTree, courseId, branch, head);
                synced += 1;
            } catch (GitAPIException | java.io.IOException | RuntimeException e) {
                failed += 1;
                String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                errors.add(ws.getNamespace() + "（" + branch + "）：" + truncate(reason));
                log.warn("课程仓库同步失败 courseId={} workspace={} branch={}: {}",
                        courseId, ws.getNamespace(), branch, reason);
            }
        }
        log.info("课程仓库手动同步完成 courseId={} synced={} failed={}", courseId, synced, failed);
        return new CourseGiteaSyncResultDTO(synced, failed, errors);
    }

    private static String truncate(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200);
    }
}
