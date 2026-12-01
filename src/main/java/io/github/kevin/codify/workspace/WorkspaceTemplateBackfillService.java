package io.github.kevin.codify.workspace;

import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.projection.WorkspaceTemplateTarget;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkspaceTemplateBackfillService {

    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceProperties workspaceProperties;

    void backfill() {
        long afterId = 0;
        while (true) {
            List<WorkspaceTemplateTarget> targets = loadTargets(afterId, 100);
            if (targets.isEmpty()) {
                return;
            }
            apply(targets);
            afterId = targets.getLast().id();
        }
    }

    List<WorkspaceTemplateTarget> loadTargets(long afterId, int limit) {
        return workspaceMapper.selectLegacyTemplateTargets(afterId, limit);
    }

    void apply(List<WorkspaceTemplateTarget> targets) {
        int changed = 0;
        Path root = workspaceRoot();
        try {
            for (WorkspaceTemplateTarget target : targets) {
                Path workspaceRoot = root.resolve(target.namespace());
                if (!Files.isDirectory(workspaceRoot)) {
                    continue;
                }
                for (String fileName : List.of("index.html", "app.js")) {
                    Path file = workspaceRoot.resolve(fileName);
                    if (!Files.isRegularFile(file)) {
                        continue;
                    }
                    String before = Files.readString(file, StandardCharsets.UTF_8);
                    String after = CourseTemplates.personalizeLegacy(
                            fileName, before, target.courseName());
                    if (!before.equals(after)) {
                        Files.writeString(file, after, StandardCharsets.UTF_8);
                        changed++;
                    }
                }
                Path loader = workspaceRoot.resolve("cdn-loader.js");
                if (Files.isRegularFile(loader) && !"EMPTY".equals(target.templateType())) {
                    String before = Files.readString(loader, StandardCharsets.UTF_8);
                    boolean vueLike = !"JQUERY".equals(target.templateType());
                    if (before.contains("Codify CDN 逐项回退加载器")
                            && vueLike
                            && (!before.contains("/__codify/vendor/vue.js")
                            || !before.contains("./vendor/vue.global.prod.js"))) {
                        Files.writeString(loader,
                                CourseTemplates.cdnLoader(target.templateType()),
                                StandardCharsets.UTF_8);
                        changed++;
                    }
                }
            }
        } catch (IOException e) {
            log.warn("历史工作区模板回填失败: {}", e.getMessage());
        }
        if (changed > 0) {
            log.info("已回填 {} 个历史工作区模板文件（补充课程名）", changed);
        }
    }

    private Path workspaceRoot() {
        Path root = Path.of(workspaceProperties.getBaseDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
            return root;
        } catch (IOException e) {
            throw new io.github.kevin.codify.common.BusinessException(
                    io.github.kevin.codify.common.ApiCode.INTERNAL,
                    "工作区根目录创建失败：" + e.getMessage());
        }
    }
}
