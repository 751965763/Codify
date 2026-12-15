package io.github.kevin.codify.workspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.entity.Workspace;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class GiteaService {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern OBJECT_ID = Pattern.compile("[0-9a-f]{40,64}");
    private static final Pattern BRANCH_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    public record RepositoryInfo(String organization, String repository, String webUrl) {
    }

    public record CommitInfo(String commitId, String message, String committedAt) {
    }

    public record BranchInfo(String name, String commitId, String message, String committedAt) {
    }

    public record TreeFileInfo(String path, String sha, long size) {
    }

    public record TreeInfo(String commitId, List<TreeFileInfo> files) {
    }

    public record BlobInfo(byte[] content) {
    }

    private final GiteaProperties properties;
    private final WorkspaceGitService gitService;
    private final HttpClient httpClient;

    @Autowired
    public GiteaService(GiteaProperties properties, WorkspaceGitService gitService) {
        this(properties, gitService, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).build());
    }

    GiteaService(GiteaProperties properties, WorkspaceGitService gitService, HttpClient httpClient) {
        this.properties = properties;
        this.gitService = gitService;
        this.httpClient = httpClient;
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    public RepositoryInfo repository(Long courseId) {
        String organization = properties.getOrgPrefix() + "-c" + courseId;
        String repository = properties.getRepoPrefix() + "-" + courseId;
        validateName(organization);
        validateName(repository);
        return new RepositoryInfo(organization, repository,
                stripTrailingSlash(properties.getWebUrl()) + "/" + organization + "/" + repository);
    }

    public RepositoryInfo ensureRepository(Long courseId) throws IOException, InterruptedException {
        if (!isEnabled()) {
            return null;
        }
        RepositoryInfo repository = repository(courseId);
        String organization = repository.organization();
        // 建组织：Gitea 的创建接口是 POST /orgs（组织名放 body）。
        // 旧实现打 POST /orgs/{org}，而该路径只支持 GET/PATCH/DELETE，Gitea 直接回 405，
        // 导致"课程仓库从未真正建出来"。组织已存在时 Gitea 回 422，视为成功。
        // 组织可见性必须是 public：Gitea 对 private/limited 组织的仓库，
        // 未登录浏览器一律回 404（"不存在或您尚未被授权"），
        // 导致课程页「在 Gitea 查看课程版本库」按钮永远是 404。
        sendIgnoringExists(HttpRequest.newBuilder(endpoint("/orgs"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(OBJECT_MAPPER.writeValueAsString(
                        java.util.Map.of("username", organization, "visibility", "public")))).build());
        // 组织下建公开仓库（内网教学场景，无需 Gitea 账号即可只读查看分支）；
        // 已存在时 Gitea 回 409/422，同样视为成功（幂等）
        sendIgnoringExists(HttpRequest.newBuilder(endpoint("/orgs/" + organization + "/repos"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(OBJECT_MAPPER.writeValueAsString(java.util.Map.of(
                        "name", repository.repository(), "private", false,
                        "default_branch", "master", "description", "Codify 课程代码版本库")))).build());
        return repository;
    }

    /** 幂等创建：已存在（409/422）不算失败，其余非 2xx 仍然抛错。 */
    private void sendIgnoringExists(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = execute(request);
        int status = response.statusCode();
        if (status == 409 || status == 422) {
            log.debug("Gitea 资源已存在，跳过创建：{} -> {}", request.uri(), status);
            return;
        }
        if (status < 200 || status >= 300) {
            throw new IOException("Gitea API " + status + " " + request.uri());
        }
    }

    public List<BranchInfo> listBranches(Long courseId) throws IOException, InterruptedException {
        JsonNode response = getJson(repositoryPath(courseId) + "/branches?limit=100");
        if (!response.isArray()) {
            throw new IOException("Gitea 分支响应格式无效");
        }
        List<BranchInfo> branches = new ArrayList<>();
        for (JsonNode branch : response) {
            JsonNode commit = branch.path("commit");
            String name = branch.path("name").asText();
            String commitId = commit.path("id").asText();
            if (name.isBlank()) {
                throw new IOException("Gitea 分支响应格式无效");
            }
            requireObjectId(commitId);
            branches.add(new BranchInfo(name, commitId, commit.path("message").asText(),
                    commit.path("timestamp").asText()));
        }
        return branches;
    }

    public List<CommitInfo> listCommits(Long courseId, String branch)
            throws IOException, InterruptedException {
        if (branch == null || !BRANCH_NAME.matcher(branch).matches()) {
            throw new IllegalArgumentException("非法 Gitea 分支名称");
        }
        JsonNode response = getJson(repositoryPath(courseId) + "/commits?sha=" + branch + "&limit=100");
        if (!response.isArray()) {
            throw new IOException("Gitea 提交历史响应格式无效");
        }
        List<CommitInfo> commits = new ArrayList<>();
        for (JsonNode entry : response) {
            String commitId = entry.path("sha").asText();
            requireObjectId(commitId);
            JsonNode commit = entry.path("commit");
            commits.add(new CommitInfo(commitId, commit.path("message").asText(),
                    commit.path("committer").path("date").asText()));
        }
        return commits;
    }

    public BranchInfo readBranch(Long courseId, String branch) throws IOException, InterruptedException {
        if (branch == null || !BRANCH_NAME.matcher(branch).matches()) {
            throw new IllegalArgumentException("非法 Gitea 分支名称");
        }
        JsonNode response = getJson(repositoryPath(courseId) + "/branches/" + branch);
        JsonNode commit = response.path("commit");
        String name = response.path("name").asText();
        String commitId = commit.path("id").asText();
        if (!branch.equals(name)) {
            throw new IOException("Gitea 分支响应格式无效");
        }
        requireObjectId(commitId);
        return new BranchInfo(name, commitId, commit.path("message").asText(),
                commit.path("timestamp").asText());
    }

    public TreeInfo readTree(Long courseId, String commitId) throws IOException, InterruptedException {
        validateObjectId(commitId);
        JsonNode response = getJson(repositoryPath(courseId) + "/git/trees/" + commitId
                + "?recursive=true");
        if (response.path("truncated").asBoolean(false) || !response.path("tree").isArray()) {
            throw new IOException("Gitea 文件树不完整");
        }
        List<TreeFileInfo> files = new ArrayList<>();
        for (JsonNode entry : response.path("tree")) {
            if (!"blob".equals(entry.path("type").asText())) {
                continue;
            }
            String path = entry.path("path").asText();
            String sha = entry.path("sha").asText();
            if (path.isBlank()) {
                throw new IOException("Gitea 文件树响应格式无效");
            }
            requireObjectId(sha);
            files.add(new TreeFileInfo(path, sha, entry.path("size").asLong(0)));
        }
        return new TreeInfo(commitId, files);
    }

    public BlobInfo readBlob(Long courseId, String sha) throws IOException, InterruptedException {
        validateObjectId(sha);
        JsonNode response = getJson(repositoryPath(courseId) + "/git/blobs/" + sha);
        String encoding = response.path("encoding").asText();
        if (!"base64".equals(encoding) || !response.path("content").isTextual()) {
            throw new IOException("Gitea 文件内容格式无效");
        }
        try {
            return new BlobInfo(Base64.getDecoder().decode(response.path("content").asText()));
        } catch (IllegalArgumentException e) {
            throw new IOException("Gitea 文件内容格式无效", e);
        }
    }

    void pushManualSnapshot(Path workTree, Workspace workspace, String commitId)
            throws IOException, InterruptedException {
        if (!isEnabled() || !properties.isSyncOnManual()) {
            return;
        }
        pushSubmission(workTree, workspace.getCourseId(),
                "workspace-u" + workspace.getUserId(), commitId);
    }

    public void pushSubmission(Path workTree, Long courseId, String branch, String commitId)
            throws IOException, InterruptedException {
        if (!isEnabled()) {
            return;
        }
        RepositoryInfo repository = ensureRepository(courseId);
        try {
            gitService.pushCommitToRemote(workTree, repository.webUrl() + ".git",
                    branch, commitId, new UsernamePasswordCredentialsProvider("oauth2",
                            properties.getAdminToken()));
        } catch (GitAPIException e) {
            throw new IOException("Git 推送 Gitea 失败", e);
        }
        log.info("Gitea 同步成功 course={} branch={} commit={}", courseId, branch, commitId);
    }

    private URI endpoint(String path) {
        return URI.create(stripTrailingSlash(properties.getApiUrl()) + path);
    }

    private JsonNode getJson(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(endpoint(path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = execute(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Gitea API " + response.statusCode());
        }
        String body = response.body();
        return body == null || body.isBlank()
                ? OBJECT_MAPPER.createObjectNode() : OBJECT_MAPPER.readTree(body);
    }

    private void send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = execute(request);
        if (response.statusCode() != 200 && response.statusCode() != 201
                && response.statusCode() != 404 && response.statusCode() != 422) {
            throw new IOException("Gitea API " + response.statusCode());
        }
    }

    private HttpResponse<String> execute(HttpRequest request) throws IOException, InterruptedException {
        HttpRequest authorized = HttpRequest.newBuilder(request.uri())
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "token " + properties.getAdminToken())
                .header("Content-Type", "application/json")
                .method(request.method(), request.bodyPublisher().orElse(HttpRequest.BodyPublishers.noBody()))
                .build();
        return httpClient.send(authorized, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String repositoryPath(Long courseId) {
        RepositoryInfo repository = repository(courseId);
        return "/repos/" + repository.organization() + "/" + repository.repository();
    }

    private static void validateObjectId(String value) {
        try {
            requireObjectId(value);
        } catch (IOException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    private static void requireObjectId(String value) throws IOException {
        if (value == null || !OBJECT_ID.matcher(value).matches()) {
            throw new IOException("Gitea 对象 ID 格式无效");
        }
    }

    private static void validateName(String value) {
        if (!value.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
            throw new IllegalArgumentException("非法 Gitea 仓库名称：" + value);
        }
    }

    private static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
