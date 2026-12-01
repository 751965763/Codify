package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.service.SysOperationLogService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("工作区文件条件写入与配额")
class WorkspaceFileServiceTest {

    @TempDir
    Path temp;

    private Workspace workspace;
    private WorkspaceProperties properties;
    private WorkspaceFileService fileService;
    private Path root;

    @BeforeEach
    void setUp() throws IOException {
        WorkspaceService workspaceService = mock(WorkspaceService.class);
        properties = new WorkspaceProperties();
        properties.setBaseDir(temp.toString());
        properties.setQuotaBytes(1024);
        properties.setMaxFileBytes(64);
        when(workspaceService.workspaceRoot()).thenReturn(temp);
        fileService = new WorkspaceFileService(workspaceService, properties,
                mock(SysOperationLogService.class));
        workspace = new Workspace();
        workspace.setId(1L);
        workspace.setNamespace("c1-u2");
        root = temp.resolve("c1-u2");
        Files.createDirectories(root);
    }

    @Test
    void firstWriteReturnsVersion() throws IOException {
        WorkspaceFileService.WriteResult result =
                fileService.write(workspace, "src/main.java", "class A {}", false, null, 2L);

        assertThat(result.path()).isEqualTo("src/main.java");
        assertThat(result.updatedAt()).isNotNull();
        assertThat(Files.readString(root.resolve("src/main.java"))).isEqualTo("class A {}");
    }

    @Test
    void staleVersionRejectedWithoutChangingContent() throws IOException {
        Files.writeString(root.resolve("a.txt"), "old");
        var first = fileService.read(workspace, "a.txt");

        assertThatThrownBy(() -> fileService.write(workspace, "a.txt", "new", true,
                first.updatedAt().minusSeconds(1).toString(), 2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo(ApiCode.CONFLICT));
        assertThat(Files.readString(root.resolve("a.txt"))).isEqualTo("old");
    }

    @Test
    void latestVersionCanOverwrite() throws IOException {
        var first = fileService.write(workspace, "a.txt", "one", false, null, 2L);
        var second = fileService.write(workspace, "a.txt", "two", true,
                first.updatedAt().toString(), 2L);

        assertThat(Files.readString(root.resolve("a.txt"))).isEqualTo("two");
        assertThat(second.updatedAt()).isAfterOrEqualTo(first.updatedAt());
    }

    @Test
    void overwriteQuotaCountsOnlySizeDelta() throws IOException {
        Files.writeString(root.resolve("a.txt"), "12345678");
        properties.setQuotaBytes(10);

        fileService.write(workspace, "a.txt", "1234567890", true, null, 2L);

        assertThat(workspace.getSizeBytes()).isEqualTo(10);
        assertThat(Files.readString(root.resolve("a.txt"))).isEqualTo("1234567890");
    }

    @Test
    void oversizedWriteIsRejected() {        properties.setMaxFileBytes(4);

        assertThatThrownBy(() -> fileService.write(workspace, "a.txt", "12345", false, null, 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("上限");
        assertThat(Files.exists(root.resolve("a.txt"))).isFalse();
    }

    @Test
    void failedReplacementPreservesOriginal() throws IOException {
        Files.writeString(root.resolve("a.txt"), "original");
        properties.setMaxFileBytes(3);

        assertThatThrownBy(() -> fileService.write(workspace, "a.txt", "replacement", true, null, 2L))
                .isInstanceOf(BusinessException.class);
        assertThat(Files.readString(root.resolve("a.txt"))).isEqualTo("original");
        try (var files = Files.list(root)) {
            assertThat(files.map(path -> path.getFileName().toString())).containsExactly("a.txt");
        }
    }
}
