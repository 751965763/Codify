package io.github.kevin.codify.workspace;

import io.github.kevin.codify.config.AttachmentProperties;
import io.github.kevin.codify.config.UploadProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 上传目录启动自检（V1.3.9）。
 *
 * <p>app 容器按 {@code read_only: true} 运行，可写目录只能靠挂载卷；V1.3 的作业附件目录
 * 曾漏配卷，登录页与其它功能都正常，只有学生上传附件时会报「附件保存失败」。
 * 这里在启动时主动创建并试写探针文件，把「目录不可写」提前暴露到启动日志里，
 * 而不是等用户在提交作业时才发现。</p>
 *
 * <p>只记录告警不阻断启动：图片、附件只是可选能力，主流程（终端、代码提交）不应因此起不来。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UploadStorageGuard implements ApplicationRunner {

    private final AttachmentProperties attachmentProperties;
    private final UploadProperties uploadProperties;

    @Override
    public void run(ApplicationArguments args) {
        checkWritable("作业附件", attachmentProperties.getDir());
        checkWritable("题目图片", uploadProperties.getDir());
    }

    private void checkWritable(String label, String configuredDir) {
        Path root;
        try {
            root = Path.of(configuredDir).toAbsolutePath().normalize();
            Files.createDirectories(root);
            Path probe = root.resolve(".write-probe-" + UUID.randomUUID());
            Files.write(probe, new byte[] {1}, StandardOpenOption.CREATE_NEW);
            Files.deleteIfExists(probe);
            log.info("{}目录可用：{}", label, root);
        } catch (IOException | RuntimeException e) {
            log.warn("{}目录不可写：{}（{}）。容器若以只读根文件系统运行，请为该目录挂载可写卷，"
                            + "否则相关上传功能会失败。",
                    label, Path.of(configuredDir).toAbsolutePath(), e.toString());
        }
    }
}