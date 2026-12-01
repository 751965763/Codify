package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kevin.codify.common.BusinessException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * AC-09 / FR-02-04：路径规范化与越界校验。
 * 构造含上级目录、绝对路径、反斜杠、隐藏文件等样例，全部必须被拒绝。
 */
@DisplayName("工作区路径规范化与越界校验（AC-09）")
class WorkspacePathUtilsTest {

    @Test
    void normalPathsShouldPass() {
        assertThat(WorkspacePathUtils.normalizeAndValidate("index.html")).isEqualTo("index.html");
        assertThat(WorkspacePathUtils.normalizeAndValidate("css/style.css")).isEqualTo("css/style.css");
        assertThat(WorkspacePathUtils.normalizeAndValidate("./a/b/./x.js")).isEqualTo("a/b/x.js");
        assertThat(WorkspacePathUtils.normalizeAndValidate("a//b")).isEqualTo("a/b");
        assertThat(WorkspacePathUtils.normalizeAndValidate("/")).isEmpty();
    }

    @Test
    void traversalSegmentsMustBeRejected() {
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("../secret"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("上级目录");
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("css/../../other-user/index.html"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("上级目录");
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("a/b/../../../etc/passwd"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("上级目录");
    }

    @Test
    void absoluteAndBackslashMustBeRejected() {
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("/etc/passwd"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("绝对路径");
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("C:/windows/system32"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("css\\style.css"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("非法字符");
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("..\\..\\secret"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void hiddenAndIllegalNamesMustBeRejected() {
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate(".git/config"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate(".env"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> WorkspacePathUtils.normalizeAndValidate("a<b>c.js"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void namespaceMustMatchStrictCharset() {
        assertThat(WorkspacePathUtils.validateNamespace("c1-u3")).isEqualTo("c1-u3");
        assertThat(WorkspacePathUtils.validateNamespace("c102-u999")).isEqualTo("c102-u999");
        assertThatThrownBy(() -> WorkspacePathUtils.validateNamespace("../other"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> WorkspacePathUtils.validateNamespace("C1_U3"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> WorkspacePathUtils.validateNamespace("-u3"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> WorkspacePathUtils.validateNamespace(""))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void ensureInsideMustGuardAgainstNormalizationDiff() {
        Path root = Path.of("/srv/workspaces/c1-u1").toAbsolutePath().normalize();
        assertThat(WorkspacePathUtils.ensureInside(root, root.resolve("css/style.css")))
                .isEqualTo(root.resolve("css/style.css"));
        // 即使 resolve 出根之外，也必须被拦截
        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(root, root.resolve("../other/index.html")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("越界");
        // Path.startsWith 按完整路径段比较，前缀相似目录也不能通过
        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(root, root.resolveSibling("c1-u10/index.html")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("越界");
    }

    @Test
    void ensureInsideAllowsNormalAndNotYetCreatedPaths(@TempDir Path temp) throws IOException {
        Path root = Files.createDirectory(temp.resolve("workspace"));
        Path nested = Files.createDirectories(root.resolve("assets/icons"));
        Files.writeString(nested.resolve("logo.png"), "image");

        assertThat(WorkspacePathUtils.ensureInside(root, nested.resolve("logo.png")))
                .isEqualTo(nested.resolve("logo.png"));
        Path futureRoot = root.resolve("new-workspace");
        assertThat(WorkspacePathUtils.ensureInside(futureRoot, futureRoot.resolve("src/main.js")))
                .isEqualTo(futureRoot.resolve("src/main.js"));
    }

    @Test
    void ensureInsideAllowsMissingChildrenBelowExistingRoot(@TempDir Path temp) throws IOException {
        Path root = Files.createDirectory(temp.resolve("workspace"));

        assertThat(WorkspacePathUtils.ensureInside(root, root.resolve("202611/new/file.png")))
                .isEqualTo(root.resolve("202611/new/file.png"));
    }

    @Test
    void ensureInsideRejectsAbsoluteAndRelativeSymlinksOutside(@TempDir Path temp) throws IOException {
        Path root = Files.createDirectory(temp.resolve("workspace"));
        Path outside = Files.createDirectory(temp.resolve("outside"));
        Files.writeString(outside.resolve("secret.txt"), "secret");
        Path nested = Files.createDirectory(root.resolve("nested"));

        Path absoluteLink = symbolicLink(root.resolve("absolute-link"), outside.resolve("secret.txt"));
        Path relativeLink = symbolicLink(nested.resolve("relative-link"), Path.of("../../outside"));

        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(root, absoluteLink))
                .isInstanceOf(BusinessException.class).hasMessageContaining("越界");
        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(root, relativeLink.resolve("secret.txt")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("越界");
        assertThat(Files.readString(outside.resolve("secret.txt"))).isEqualTo("secret");
    }

    @Test
    void ensureInsideRejectsDanglingExternalLinkButAllowsInternalLink(@TempDir Path temp) throws IOException {
        Path root = Files.createDirectory(temp.resolve("workspace"));
        Path real = Files.createDirectory(root.resolve("real"));
        Files.writeString(real.resolve("ok.txt"), "ok");
        Path internal = symbolicLink(root.resolve("internal"), Path.of("real"));
        Path dangling = symbolicLink(root.resolve("dangling"), temp.resolve("missing/secret.txt"));

        assertThat(WorkspacePathUtils.ensureInside(root, internal.resolve("ok.txt")))
                .isEqualTo(internal.resolve("ok.txt"));
        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(root, internal))
                .isInstanceOf(BusinessException.class).hasMessageContaining("越界");
        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(root, dangling))
                .isInstanceOf(BusinessException.class).hasMessageContaining("越界");
    }

    @Test
    void ensureInsideRejectsSymlinkedWorkspaceRoot(@TempDir Path temp) throws IOException {
        Path realRoot = Files.createDirectory(temp.resolve("outside"));
        Path rootLink = symbolicLink(temp.resolve("workspace"), realRoot);

        assertThatThrownBy(() -> WorkspacePathUtils.ensureInside(temp, rootLink))
                .isInstanceOf(BusinessException.class).hasMessageContaining("越界");
    }

    /** Windows 未授予符号链接权限时跳过该用例；Linux 上创建失败仍会使测试失败。 */
    private Path symbolicLink(Path link, Path target) throws IOException {
        try {
            return Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | SecurityException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "当前系统不支持创建符号链接");
            return null;
        } catch (IOException e) {
            if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) {
                org.junit.jupiter.api.Assumptions.assumeTrue(false, "Windows 未授予符号链接权限");
                return null;
            }
            throw e;
        }
    }
}
