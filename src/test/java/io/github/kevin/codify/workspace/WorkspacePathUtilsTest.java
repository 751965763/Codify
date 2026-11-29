package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kevin.codify.common.BusinessException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
    }
}
