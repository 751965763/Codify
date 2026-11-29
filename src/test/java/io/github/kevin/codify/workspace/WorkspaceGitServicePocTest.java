package io.github.kevin.codify.workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sprint 0 PoC：JGit 服务端 commit / tag / diff / archive 链路验证。
 *
 * <p>开发计划 Sprint 0 任务「JGit 提交与打包验证」的自动化验收：
 * 在干净临时目录上跑通全链路并断言每一步产物。
 */
class WorkspaceGitServicePocTest {

    @TempDir
    Path tempDir;

    @Test
    void fullChainShouldWorkWithoutNativeGit() throws Exception {
        WorkspaceGitService service = new WorkspaceGitService();
        List<String> steps = service.runPocChain(tempDir);

        // init / commit / tag / log / diff / archive 全部执行
        assertThat(steps).hasSize(7);
        assertThat(steps.get(0)).startsWith("init:");
        assertThat(steps.get(1)).startsWith("commit1:").doesNotContain("null");
        assertThat(steps.get(2)).startsWith("commit2:");
        assertThat(steps.get(3)).startsWith("tag: v1 ->");
        assertThat(steps.get(4)).isEqualTo("log: 2 commits");
        assertThat(steps.get(5)).isEqualTo("diff: 1 changed files");
        assertThat(steps.get(6)).matches("archive: \\d+ bytes -> poc-archive\\.zip");

        // 归档文件真实落盘且非空（zip magic: PK）
        Path archive = tempDir.resolve("poc-archive.zip");
        byte[] head = new byte[2];
        try (var in = java.nio.file.Files.newInputStream(archive)) {
            int n = in.readNBytes(head, 0, 2);
            assertThat(n).isEqualTo(2);
            assertThat(head).isEqualTo(new byte[]{'P', 'K'});
        }
    }
}
