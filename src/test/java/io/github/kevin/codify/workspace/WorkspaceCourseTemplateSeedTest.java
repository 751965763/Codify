package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import io.github.kevin.codify.entity.EduCourse;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduTeacherCourseMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.service.CourseTemplateService;
import io.github.kevin.codify.service.CourseTemplateService.SeedFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("工作区首次进入：课程案例模板优先于内置模板且不回填覆盖")
class WorkspaceCourseTemplateSeedTest {

    @TempDir
    Path tempDir;

    private WorkspaceMapper workspaceMapper;
    private CourseTemplateService courseTemplateService;
    private WorkspaceService service;

    @BeforeEach
    void setUp() {
        workspaceMapper = mock(WorkspaceMapper.class);
        EduCourseMapper courseMapper = mock(EduCourseMapper.class);
        WorkspaceProperties workspaceProperties = new WorkspaceProperties();
        workspaceProperties.setBaseDir(tempDir.toString());
        PreviewProperties previewProperties = new PreviewProperties();
        previewProperties.setUrlTemplate("http://localhost:8090/preview/{namespace}/");
        courseTemplateService = mock(CourseTemplateService.class);
        service = new WorkspaceService(workspaceMapper, courseMapper,
                mock(EduEnrollmentMapper.class), mock(EduTeacherCourseMapper.class),
                workspaceProperties, previewProperties,
                mock(WorkspaceTemplateBackfillService.class), mock(WorkspacePreviewBackfillService.class),
                courseTemplateService);

        EduCourse course = new EduCourse();
        course.setId(1L);
        course.setName("Web 前端实训");
        course.setTemplateType("VUE");
        when(courseMapper.selectById(1L)).thenReturn(course);
        when(workspaceMapper.selectOne(any())).thenReturn(null);
        when(workspaceMapper.insert(any(Workspace.class))).thenReturn(1);
    }

    @Test
    @DisplayName("模板存在时按模板文件与目录结构落盘")
    void seedsCourseTemplateFilesInsteadOfBuiltinTemplate() throws IOException {
        when(courseTemplateService.seedFiles(1L)).thenReturn(List.of(
                new SeedFile("index.html", "<html>案例</html>".getBytes(StandardCharsets.UTF_8)),
                new SeedFile("assets/app.js", "console.log('case')".getBytes(StandardCharsets.UTF_8))));

        service.getOrCreate(9L, 1L);

        Path root = tempDir.resolve("c1-u9");
        assertThat(Files.readString(root.resolve("index.html"), StandardCharsets.UTF_8))
                .isEqualTo("<html>案例</html>");
        assertThat(Files.readString(root.resolve("assets/app.js"), StandardCharsets.UTF_8))
                .isEqualTo("console.log('case')");
        // 内置模板的 style.css 不再出现：学生看到的就是教师上传的那一套
        assertThat(Files.exists(root.resolve("style.css"))).isFalse();
    }

    @Test
    @DisplayName("未配置模板的课程回退内置模板")
    void fallsBackToBuiltinTemplateWithoutCourseTemplate() throws IOException {
        when(courseTemplateService.seedFiles(1L)).thenReturn(List.of());

        service.getOrCreate(9L, 1L);

        Path root = tempDir.resolve("c1-u9");
        assertThat(Files.exists(root.resolve("index.html"))).isTrue();
        assertThat(Files.exists(root.resolve("cdn-loader.js"))).isTrue();
    }

    @Test
    @DisplayName("模板更新不重下发：已存在的工作区目录保持学生代码")
    void doesNotReseedExistingWorkspaceDirectory() throws IOException {
        when(courseTemplateService.seedFiles(1L)).thenReturn(List.of(
                new SeedFile("index.html", "<html>第一版</html>".getBytes(StandardCharsets.UTF_8))));
        service.getOrCreate(9L, 1L);

        when(courseTemplateService.seedFiles(1L)).thenReturn(List.of(
                new SeedFile("index.html", "<html>第二版</html>".getBytes(StandardCharsets.UTF_8))));
        Workspace existing = new Workspace();
        existing.setId(5L);
        existing.setUserId(9L);
        existing.setCourseId(1L);
        existing.setNamespace("c1-u9");
        when(workspaceMapper.selectOne(any(Wrapper.class))).thenReturn(existing);

        service.getOrCreate(9L, 1L);

        assertThat(Files.readString(tempDir.resolve("c1-u9/index.html"), StandardCharsets.UTF_8))
                .isEqualTo("<html>第一版</html>");
    }
}
