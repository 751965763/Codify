package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.web.dto.resp.GiteaBranchesDTO;
import io.github.kevin.codify.web.dto.resp.GiteaFileDTO;
import io.github.kevin.codify.web.dto.resp.GiteaTreeDTO;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("作业 Gitea 分支浏览服务")
class SubmissionGiteaServiceTest {

    private static final String COMMIT = "a".repeat(40);
    private static final String SHA = "b".repeat(40);
    private final SubmissionService submissionService = mock(SubmissionService.class);
    private final GiteaService giteaService = mock(GiteaService.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final SubmissionGiteaService service =
            new SubmissionGiteaService(submissionService, giteaService, userMapper);

    @Test
    @DisplayName("仅返回本作业已提交学生分支并以学生 ID 作为 Gitea 用户名")
    void filtersBranchesByAssignmentAndSubmittedStudents() throws Exception {
        when(submissionService.assignmentSubmissionScope(4L))
                .thenReturn(new SubmissionService.AssignmentSubmissionScope(9L, List.of(8L, 10L)));
        when(giteaService.repository(9L)).thenReturn(repository());
        when(giteaService.isEnabled()).thenReturn(true);
        when(giteaService.listBranches(9L)).thenReturn(List.of(
                branch("a4-u8"), branch("a4-u10"), branch("a5-u8"),
                branch("a4-u999"), branch("master")));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(
                user(8L, "250901Z0147", "王磊"), user(10L, "250901Z0149", null)));

        GiteaBranchesDTO result = service.branches(4L);

        assertThat(result.enabled()).isTrue();
        assertThat(result.branches()).extracting(GiteaBranchesDTO.Branch::studentId)
                .containsExactly(8L, 10L);
        assertThat(result.branches()).extracting(GiteaBranchesDTO.Branch::giteaUsername)
                .containsExactly("8", "10");
        assertThat(result.branches()).extracting(GiteaBranchesDTO.Branch::studentName)
                .containsExactly("王磊", "250901Z0149");
        assertThat(result.branches().getFirst().webUrl())
                .isEqualTo("http://gitea.test/codify-c9/course-9/src/branch/a4-u8");
    }

    @Test
    @DisplayName("查不到用户时学生名回退到学生 ID，不影响分支列表")
    void fallsBackToStudentIdWhenUserMissing() throws Exception {
        when(submissionService.assignmentSubmissionScope(4L))
                .thenReturn(new SubmissionService.AssignmentSubmissionScope(9L, List.of(8L)));
        when(giteaService.repository(9L)).thenReturn(repository());
        when(giteaService.isEnabled()).thenReturn(true);
        when(giteaService.listBranches(9L)).thenReturn(List.of(branch("a4-u8")));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());

        GiteaBranchesDTO result = service.branches(4L);

        assertThat(result.branches()).extracting(GiteaBranchesDTO.Branch::studentName)
                .containsExactly("8");
    }

    @Test
    @DisplayName("Gitea 未启用时返回明确状态且不请求远程接口")
    void disabledIntegrationDoesNotCallRemote() throws Exception {
        when(submissionService.assignmentSubmissionScope(4L))
                .thenReturn(new SubmissionService.AssignmentSubmissionScope(9L, List.of(8L)));
        when(giteaService.repository(9L)).thenReturn(repository());
        when(giteaService.isEnabled()).thenReturn(false);

        GiteaBranchesDTO result = service.branches(4L);

        assertThat(result.enabled()).isFalse();
        assertThat(result.branches()).isEmpty();
        verify(giteaService, never()).listBranches(any());
    }

    @Test
    @DisplayName("分支文件树先校验作业分支归属")
    void authorizesBranchBeforeReadingTree() throws Exception {
        when(submissionService.authorizedBranchCourseId(4L, "a4-u8")).thenReturn(9L);
        when(giteaService.isEnabled()).thenReturn(true);
        when(giteaService.readBranch(9L, "a4-u8")).thenReturn(branch("a4-u8"));
        when(giteaService.readTree(9L, COMMIT))
                .thenReturn(new GiteaService.TreeInfo(COMMIT,
                        List.of(new GiteaService.TreeFileInfo("index.html", SHA, 12))));

        GiteaTreeDTO result = service.tree(4L, "a4-u8", null);

        assertThat(result.commitId()).isEqualTo(COMMIT);
        assertThat(result.files()).singleElement()
                .satisfies(file -> assertThat(file.path()).isEqualTo("index.html"));
        verify(submissionService).authorizedBranchCourseId(4L, "a4-u8");
    }

    @Test
    @DisplayName("文件内容从当前分支提交树解析且支持只读文本")
    void readsTextFileFromAuthorizedBranch() throws Exception {
        stubTree();
        when(giteaService.readBlob(9L, SHA))
                .thenReturn(new GiteaService.BlobInfo("<h1>ok</h1>".getBytes(StandardCharsets.UTF_8)));

        GiteaFileDTO result = service.file(4L, "a4-u8", "index.html", null);

        assertThat(result.binary()).isFalse();
        assertThat(result.content()).isEqualTo("<h1>ok</h1>");
        assertThat(result.commitId()).isEqualTo(COMMIT);
    }

    @Test
    @DisplayName("路径穿越在数据库和 Gitea 请求前拒绝")
    void rejectsPathTraversalBeforeAccess() {
        assertThatThrownBy(() -> service.file(4L, "a4-u8", "../secret", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("文件路径无效");
        verifyNoInteractions(submissionService, giteaService);
    }

    @Test
    @DisplayName("非本作业学生分支在远程读取前拒绝")
    void rejectsUnsubmittedStudentBranch() {
        doThrow(new BusinessException(ApiCode.NOT_FOUND, "Gitea 分支不存在"))
                .when(submissionService).authorizedBranchCourseId(4L, "a4-u99");

        assertThatThrownBy(() -> service.tree(4L, "a4-u99", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Gitea 分支不存在");
        verifyNoInteractions(giteaService);
    }

    @Test
    @DisplayName("分支树中不存在的文件不会被替换为任意 blob")
    void rejectsFileOutsideBranchTree() throws Exception {
        stubTree();

        assertThatThrownBy(() -> service.file(4L, "a4-u8", "secret.txt", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("分支文件不存在");
        verify(giteaService, never()).readBlob(any(), any());
    }

    @Test
    @DisplayName("历史提交必须属于当前学生分支")
    void rejectsCommitOutsideBranchHistory() throws Exception {
        when(submissionService.authorizedBranchCourseId(4L, "a4-u8")).thenReturn(9L);
        when(giteaService.isEnabled()).thenReturn(true);
        when(giteaService.listCommits(9L, "a4-u8"))
                .thenReturn(List.of(new GiteaService.CommitInfo(COMMIT, "提交", "time")));

        assertThatThrownBy(() -> service.tree(4L, "a4-u8", "f".repeat(40)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("提交不属于该学生分支");
        verify(giteaService, never()).readTree(any(), any());
    }

    private void stubTree() throws Exception {
        when(submissionService.authorizedBranchCourseId(4L, "a4-u8")).thenReturn(9L);
        when(giteaService.isEnabled()).thenReturn(true);
        when(giteaService.readBranch(9L, "a4-u8")).thenReturn(branch("a4-u8"));
        when(giteaService.readTree(9L, COMMIT))
                .thenReturn(new GiteaService.TreeInfo(COMMIT,
                        List.of(new GiteaService.TreeFileInfo("index.html", SHA, 12))));
    }

    private GiteaService.BranchInfo branch(String name) {
        return new GiteaService.BranchInfo(name, COMMIT, "提交", "2026-11-29T10:00:00Z");
    }

    private User user(Long id, String username, String nickname) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setNickname(nickname);
        return user;
    }

    private GiteaService.RepositoryInfo repository() {
        return new GiteaService.RepositoryInfo("codify-c9", "course-9",
                "http://gitea.test/codify-c9/course-9");
    }
}
