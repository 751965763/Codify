package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Gitea 分支与文件 API")
class GiteaServiceTest {

    private static final String COMMIT = "a".repeat(40);
    private final HttpClient httpClient = mock(HttpClient.class);
    private final WorkspaceGitService gitService = mock(WorkspaceGitService.class);
    private final GiteaService service = new GiteaService(properties(), gitService, httpClient);

    @Test
    @DisplayName("分支列表解析最新提交信息")
    void listsBranchCommitMetadata() throws Exception {
        respond(200, """
                [{"name":"a4-u8","commit":{"id":"%s","message":"第 2 次提交","timestamp":"2026-11-29T10:00:00Z"}}]
                """.formatted(COMMIT));

        assertThat(service.listBranches(9L)).singleElement().satisfies(branch -> {
            assertThat(branch.name()).isEqualTo("a4-u8");
            assertThat(branch.commitId()).isEqualTo(COMMIT);
            assertThat(branch.message()).isEqualTo("第 2 次提交");
            assertThat(branch.committedAt()).isEqualTo("2026-11-29T10:00:00Z");
        });
    }

    @Test
    @DisplayName("文件树保留提交 ID 且只返回文件节点")
    void readsRecursiveTreeFiles() throws Exception {
        String blob = "b".repeat(40);
        respond(200, """
                {"truncated":false,"tree":[
                  {"type":"tree","path":"src"},
                  {"type":"blob","path":"src/main.js","sha":"%s","size":12}
                ]}
                """.formatted(blob));

        GiteaService.TreeInfo tree = service.readTree(9L, COMMIT);

        assertThat(tree.commitId()).isEqualTo(COMMIT);
        assertThat(tree.files()).singleElement().satisfies(file -> {
            assertThat(file.path()).isEqualTo("src/main.js");
            assertThat(file.sha()).isEqualTo(blob);
            assertThat(file.size()).isEqualTo(12);
        });
    }

    @Test
    @DisplayName("按对象 ID 读取并解码 Gitea 文件内容")
    void decodesBlobContent() throws Exception {
        String sha = "c".repeat(40);
        respond(200, """
                {"encoding":"base64","content":"Y29uc29sZS5sb2coJ2hpJyk7"}
                """);

        assertThat(service.readBlob(9L, sha).content())
                .isEqualTo("console.log('hi');".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("非法分支名在远程请求前拒绝")
    void rejectsInvalidBranchBeforeRequest() {
        assertThatThrownBy(() -> service.readBranch(9L, "../master"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(httpClient);
    }

    @Test
    @DisplayName("读取接口不把 Gitea 404 当作成功")
    void readEndpointsRejectNotFound() throws Exception {
        respond(404, "{\"message\":\"Not Found\"}");

        assertThatThrownBy(() -> service.listBranches(9L))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("404");
    }

    @Test
    @DisplayName("提交历史解析 SHA、消息与提交时间")
    void listsCommitHistory() throws Exception {
        String older = "e".repeat(40);
        respond(200, """
                [
                  {"sha":"%s","commit":{"message":"第二次提交","committer":{"date":"2026-11-29T11:00:00Z"}}},
                  {"sha":"%s","commit":{"message":"首次提交","committer":{"date":"2026-11-29T10:00:00Z"}}}
                ]
                """.formatted(COMMIT, older));

        assertThat(service.listCommits(9L, "a4-u8")).extracting(GiteaService.CommitInfo::commitId)
                .containsExactly(COMMIT, older);
    }

    @Test
    @DisplayName("分支详情返回请求分支的提交信息")
    void readsRequestedBranch() throws Exception {
        respond(200, """
                {"name":"a4-u8","commit":{"id":"%s","message":"第 2 次提交","timestamp":"2026-11-29T10:00:00Z"}}
                """.formatted(COMMIT));

        GiteaService.BranchInfo branch = service.readBranch(9L, "a4-u8");

        assertThat(branch.name()).isEqualTo("a4-u8");
        assertThat(branch.commitId()).isEqualTo(COMMIT);
        assertThat(branch.message()).isEqualTo("第 2 次提交");
    }

    @Test
    @DisplayName("分支详情名称与请求不一致时拒绝解析")
    void rejectsMismatchedBranchName() throws Exception {
        respond(200, """
                {"name":"master","commit":{"id":"%s","message":"默认分支","timestamp":"2026-11-29T10:00:00Z"}}
                """.formatted(COMMIT));

        assertThatThrownBy(() -> service.readBranch(9L, "a4-u8"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("分支响应格式无效");
    }

    @Test
    @DisplayName("分支响应缺少名称时拒绝解析")
    void rejectsBranchWithoutName() throws Exception {
        respond(200, """
                [{"commit":{"id":"%s","message":"提交","timestamp":"2026-11-29T10:00:00Z"}}]
                """.formatted(COMMIT));

        assertThatThrownBy(() -> service.listBranches(9L))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("分支响应格式无效");
    }

    @Test
    @DisplayName("文件树 blob 缺少有效路径或对象 ID 时拒绝解析")
    void rejectsMalformedTreeEntries() throws Exception {
        String sha = "d".repeat(40);
        respond(200, """
                {"truncated":false,"tree":[
                  {"type":"blob","path":"","sha":"%s","size":1},
                  {"type":"blob","path":"main.js","sha":"invalid","size":1}
                ]}
                """.formatted(sha));

        assertThatThrownBy(() -> service.readTree(9L, COMMIT))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("文件树响应格式无效");
    }

    @Test
    @DisplayName("blob 编码不是 base64 时拒绝解析")
    void rejectsUnsupportedBlobEncoding() throws Exception {
        respond(200, "{\"encoding\":\"none\",\"content\":\"Y29uc29sZS5sb2coJ2hpJyk7\"}");

        assertThatThrownBy(() -> service.readBlob(9L, "c".repeat(40)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("文件内容格式无效");
    }

    @Test
    @DisplayName("blob base64 内容损坏时转换为读取失败")
    void rejectsInvalidBlobBase64() throws Exception {
        respond(200, "{\"encoding\":\"base64\",\"content\":\"not-base64!\"}");

        assertThatThrownBy(() -> service.readBlob(9L, "c".repeat(40)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("文件内容格式无效");
    }

    @Test
    @DisplayName("推送异常向提交同步服务传播，避免静默丢失失败状态")
    void pushFailurePropagatesToSubmissionSync() throws Exception {
        GiteaService spy = spy(service);
        doReturn(new GiteaService.RepositoryInfo("org-c9", "repo-9", "http://gitea.test/org-c9/repo-9"))
                .when(spy).ensureRepository(9L);
        doThrow(new IOException("push failed")).when(gitService)
                .pushCommitToRemote(any(), any(), any(), any(), any());

        assertThatThrownBy(() -> spy.pushSubmission(java.nio.file.Path.of("worktree"),
                9L, "a4-u8", COMMIT)).isInstanceOf(IOException.class).hasMessageContaining("push failed");
    }

    private void respond(int status, String body) throws IOException, InterruptedException {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        doReturn(response).when(httpClient).send(any(HttpRequest.class), any());
    }

    private GiteaProperties properties() {
        GiteaProperties properties = new GiteaProperties();
        properties.setEnabled(true);
        properties.setApiUrl("http://gitea.test/api/v1");
        properties.setWebUrl("http://gitea.test");
        properties.setAdminToken("unit-test-token");
        return properties;
    }
}
