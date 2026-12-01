package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.entity.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorkspacePublishServiceTest {

    @TempDir
    Path temp;

    @Test
    void injectsCoursePolicyIntoHtmlAndLeavesOtherAssetsUnchanged() throws IOException {
        Path source = Files.createDirectories(temp.resolve("workspace/ns-1"));
        Files.writeString(source.resolve("index.html"),
                "<!doctype html><html><HEAD data-x=\"1\"><title>Demo</title></HEAD><body>Hello</body></html>");
        Files.writeString(source.resolve("PAGE.HTM"), "<p>No head</p>");
        Files.writeString(source.resolve("app.js"), "console.log('demo');");
        PublishProperties properties = new PublishProperties();
        properties.setBaseDir(temp.resolve("published").toString());
        WorkspaceService workspaces = mock(WorkspaceService.class);
        when(workspaces.workspaceRoot()).thenReturn(temp.resolve("workspace"));
        when(workspaces.cdnAllowlist(11L)).thenReturn("[\"https://mirror.example.com/lib/vue.js\"]");
        Workspace workspace = new Workspace();
        workspace.setId(11L);
        workspace.setUserId(22L);
        workspace.setNamespace("ns-1");
        WorkspacePublishService service = new WorkspacePublishService(workspaces, properties);

        WorkspacePublishService.PublishResult result = service.publish(workspace);

        Path published = temp.resolve("published/22");
        String index = Files.readString(published.resolve("index.html"));
        assertThat(index).contains("<HEAD data-x=\"1\"><meta http-equiv=\"Content-Security-Policy\"")
                .contains("https://mirror.example.com")
                .doesNotContain("cdn.jsdelivr.net", "unpkg.com", "cdnjs.cloudflare.com")
                .contains("connect-src 'none'")
                .doesNotContain("allow-same-origin")
                .contains("<title>Demo</title>")
                .endsWith("</HEAD><body>Hello</body></html>");
        assertThat(Files.readString(published.resolve("PAGE.HTM")))
                .startsWith("<meta http-equiv=\"Content-Security-Policy\"")
                .endsWith("<p>No head</p>");
        assertThat(Files.readString(published.resolve("app.js"))).isEqualTo("console.log('demo');");
        assertThat(result.fileCount()).isEqualTo(3);
        assertThat(result.sizeBytes()).isPositive();
    }

    @Test
    void emptyAllowlistUsesDefaultIsolatedPolicy() throws IOException {
        Path source = Files.createDirectories(temp.resolve("workspace/ns-default"));
        Files.writeString(source.resolve("index.html"), "<html><head></head><body></body></html>");
        PublishProperties properties = new PublishProperties();
        properties.setBaseDir(temp.resolve("published").toString());
        WorkspaceService workspaces = mock(WorkspaceService.class);
        when(workspaces.workspaceRoot()).thenReturn(temp.resolve("workspace"));
        when(workspaces.cdnAllowlist(1L)).thenReturn(null);
        Workspace workspace = new Workspace();
        workspace.setId(1L);
        workspace.setUserId(2L);
        workspace.setNamespace("ns-default");

        new WorkspacePublishService(workspaces, properties).publish(workspace);

        String html = Files.readString(temp.resolve("published/2/index.html"), StandardCharsets.UTF_8);
        assertThat(html).contains("cdn.jsdelivr.net", "unpkg.com", "cdnjs.cloudflare.com",
                "object-src 'none'", "form-action 'none'", "sandbox allow-scripts");
    }
}
