package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.web.dto.resp.GiteaBranchesDTO;
import io.github.kevin.codify.web.dto.resp.GiteaCommitsDTO;
import io.github.kevin.codify.web.dto.resp.GiteaFileDTO;
import io.github.kevin.codify.web.dto.resp.GiteaTreeDTO;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubmissionGiteaService {

    private static final long MAX_PREVIEW_BYTES = 2 * 1024 * 1024;
    private static final Pattern SUBMISSION_BRANCH = Pattern.compile("a(\\d+)-u(\\d+)");

    private final SubmissionService submissionService;
    private final GiteaService giteaService;
    private final UserMapper userMapper;

    public GiteaBranchesDTO branches(Long assignmentId) {
        SubmissionService.AssignmentSubmissionScope scope =
                submissionService.assignmentSubmissionScope(assignmentId);
        GiteaService.RepositoryInfo repository = giteaService.repository(scope.courseId());
        if (!giteaService.isEnabled()) {
            return new GiteaBranchesDTO(false, repository.webUrl(), java.util.List.of());
        }
        try {
            Map<Long, String> studentNames = loadStudentNames(scope.studentIds());
            var branches = giteaService.listBranches(scope.courseId()).stream()
                    .map(branch -> toBranch(assignmentId, branch, scope.studentIds(),
                            repository.webUrl(), studentNames))
                    .filter(java.util.Objects::nonNull)
                    .sorted(Comparator.comparing(GiteaBranchesDTO.Branch::studentId))
                    .toList();
            return new GiteaBranchesDTO(true, repository.webUrl(), branches);
        } catch (IOException e) {
            throw failure(assignmentId, null, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(assignmentId, null, e);
        }
    }

    /**
     * 一次性取回本作业全部提交学生的展示名。
     *
     * <p>分支名里只有学生 ID（a{作业}-u{学生}），教师在列表里看到的是「学生 46」这类
     * 无意义标签。这里批量查用户表补上昵称，避免 N+1 查询。</p>
     */
    private Map<Long, String> loadStudentNames(List<Long> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) {
            return Map.of();
        }
        List<User> users = userMapper.selectBatchIds(studentIds);
        if (users == null || users.isEmpty()) {
            return Map.of();
        }
        return users.stream().collect(Collectors.toMap(
                User::getId, SubmissionGiteaService::displayName, (first, second) -> first));
    }

    /** 昵称优先，缺失时回退用户名，再回退 ID，保证前端总有可显示的文本。 */
    private static String displayName(User user) {
        String nickname = user.getNickname();
        if (nickname != null && !nickname.isBlank()) {
            return nickname.trim();
        }
        String username = user.getUsername();
        if (username != null && !username.isBlank()) {
            return username.trim();
        }
        return String.valueOf(user.getId());
    }

    public GiteaCommitsDTO commits(Long assignmentId, String branch) {
        Long courseId = submissionService.authorizedBranchCourseId(assignmentId, branch);
        requireEnabled();
        GiteaService.RepositoryInfo repository = giteaService.repository(courseId);
        try {
            var commits = giteaService.listCommits(courseId, branch).stream()
                    .map(commit -> new GiteaCommitsDTO.Commit(commit.commitId(), commit.message(),
                            commit.committedAt(), repository.webUrl() + "/commit/" + commit.commitId()))
                    .toList();
            return new GiteaCommitsDTO(branch, repository.webUrl(), commits);
        } catch (IOException e) {
            throw failure(assignmentId, branch, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(assignmentId, branch, e);
        }
    }

    public GiteaTreeDTO tree(Long assignmentId, String branch, String commitId) {
        Long courseId = submissionService.authorizedBranchCourseId(assignmentId, branch);
        requireEnabled();
        try {
            GiteaService.TreeInfo tree = giteaService.readTree(courseId,
                    branchCommitId(courseId, branch, commitId));
            var files = tree.files().stream()
                    .filter(file -> !file.path().isBlank())
                    .map(file -> new GiteaTreeDTO.File(file.path(), file.sha(), file.size()))
                    .toList();
            return new GiteaTreeDTO(branch, tree.commitId(), files);
        } catch (IOException e) {
            throw failure(assignmentId, branch, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(assignmentId, branch, e);
        }
    }

    public GiteaFileDTO file(Long assignmentId, String branch, String path, String commitId) {
        validatePath(path);
        Long courseId = submissionService.authorizedBranchCourseId(assignmentId, branch);
        requireEnabled();
        try {
            GiteaService.TreeInfo tree = giteaService.readTree(courseId,
                    branchCommitId(courseId, branch, commitId));
            GiteaService.TreeFileInfo file = tree.files().stream()
                    .filter(candidate -> candidate.path().equals(path))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(ApiCode.NOT_FOUND, "分支文件不存在"));
            if (file.size() > MAX_PREVIEW_BYTES) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "文件超过 2 MB，请通过 Gitea 查看或下载");
            }
            byte[] content = giteaService.readBlob(courseId, file.sha()).content();
            if (content.length > MAX_PREVIEW_BYTES) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "文件超过 2 MB，请通过 Gitea 查看或下载");
            }
            TextContent text = decodeText(content);
            return new GiteaFileDTO(branch, tree.commitId(), path, file.sha(), content.length,
                    text.binary(), text.content());
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw failure(assignmentId, branch, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(assignmentId, branch, e);
        }
    }

    private String branchCommitId(Long courseId, String branch, String commitId)
            throws IOException, InterruptedException {
        if (commitId != null && !commitId.isBlank()) {
            String normalized = commitId.toLowerCase();
            boolean reachable = giteaService.listCommits(courseId, branch).stream()
                    .anyMatch(commit -> commit.commitId().equalsIgnoreCase(normalized));
            if (!reachable) {
                throw new BusinessException(ApiCode.NOT_FOUND, "提交不属于该学生分支");
            }
            return normalized;
        }
        return giteaService.readBranch(courseId, branch).commitId();
    }

    private GiteaBranchesDTO.Branch toBranch(
            Long assignmentId, GiteaService.BranchInfo branch,
            java.util.List<Long> studentIds, String repositoryUrl,
            Map<Long, String> studentNames) {
        var matcher = SUBMISSION_BRANCH.matcher(branch.name());
        if (!matcher.matches()) {
            return null;
        }
        try {
            Long branchAssignmentId = Long.valueOf(matcher.group(1));
            Long studentId = Long.valueOf(matcher.group(2));
            if (!assignmentId.equals(branchAssignmentId) || !studentIds.contains(studentId)) {
                return null;
            }
            String studentName = studentNames.getOrDefault(studentId, String.valueOf(studentId));
            return new GiteaBranchesDTO.Branch(studentId, studentName, String.valueOf(studentId),
                    branch.name(), branch.commitId(), branch.message(), branch.committedAt(),
                    repositoryUrl + "/src/branch/" + branch.name());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void validatePath(String path) {
        if (path == null || path.isBlank() || path.length() > 1024
                || path.startsWith("/") || path.contains("\\") || path.indexOf('\0') >= 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径无效");
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径无效");
            }
        }
    }

    private static TextContent decodeText(byte[] content) {
        for (byte value : content) {
            if (value == 0) {
                return new TextContent(true, null);
            }
        }
        var decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return new TextContent(false, decoder.decode(ByteBuffer.wrap(content)).toString());
        } catch (CharacterCodingException e) {
            return new TextContent(true, null);
        }
    }

    private void requireEnabled() {
        if (!giteaService.isEnabled()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "Gitea 未启用或尚未配置");
        }
    }

    private BusinessException failure(Long assignmentId, String branch, Exception error) {
        log.warn("Gitea 代码读取失败 assignment={} branch={}: {}",
                assignmentId, branch, error.getMessage());
        return new BusinessException(ApiCode.INTERNAL, "Gitea 暂不可用，请稍后重试");
    }

    private record TextContent(boolean binary, String content) {
    }
}
