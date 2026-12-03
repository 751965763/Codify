package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduCourseTemplate;
import io.github.kevin.codify.entity.EduCourseTemplateFile;
import io.github.kevin.codify.mapper.EduCourseTemplateFileMapper;
import io.github.kevin.codify.mapper.EduCourseTemplateMapper;
import io.github.kevin.codify.mapper.projection.CourseTemplateProjection.FileMetaRow;
import io.github.kevin.codify.mapper.projection.CourseTemplateProjection.SeedRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.service.CourseTemplateService.SeedFile;
import io.github.kevin.codify.web.dto.req.CourseTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.CourseTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.CourseTemplateDTO;
import io.github.kevin.codify.workspace.CourseTemplateProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

@DisplayName("课程案例模板：导入限量、路径安全与入口同步")
class CourseTemplateServiceTest {

    private final List<EduCourseTemplateFile> fileRows = new ArrayList<>();
    private final AtomicLong fileIds = new AtomicLong(100);
    private final CourseTemplateProperties properties = new CourseTemplateProperties();

    private EduCourseTemplate template;
    private EduCourseTemplateMapper templateMapper;
    private EduCourseTemplateFileMapper fileMapper;
    private CourseService courseService;
    private CourseTemplateServiceImpl service;

    @BeforeEach
    void setUp() {
        templateMapper = mock(EduCourseTemplateMapper.class);
        fileMapper = mock(EduCourseTemplateFileMapper.class);
        courseService = mock(CourseService.class);
        service = new CourseTemplateServiceImpl(templateMapper, fileMapper, courseService, properties);

        when(templateMapper.selectOne(any())).thenAnswer(invocation -> template);
        when(templateMapper.insert(any(EduCourseTemplate.class))).thenAnswer(invocation -> {
            template = invocation.getArgument(0);
            template.setId(7L);
            return 1;
        });
        when(templateMapper.selectById(7L)).thenAnswer(invocation -> template);
        when(templateMapper.updateById(any(EduCourseTemplate.class))).thenReturn(1);

        when(fileMapper.selectMetadata(any())).thenAnswer(invocation -> {
            Long templateId = invocation.getArgument(0);
            return fileRows.stream()
                    .filter(file -> Objects.equals(file.getTemplateId(), templateId))
                    .sorted(Comparator.comparing(EduCourseTemplateFile::getFilePath))
                    .map(CourseTemplateServiceTest::toMeta)
                    .toList();
        });
        when(fileMapper.selectById(any(Serializable.class))).thenAnswer(invocation -> {
            Long id = ((Number) invocation.getArgument(0)).longValue();
            return fileRows.stream().filter(file -> file.getId().equals(id)).findFirst().orElse(null);
        });
        when(fileMapper.insert(any(EduCourseTemplateFile.class))).thenAnswer(invocation -> {
            EduCourseTemplateFile file = copy(invocation.getArgument(0));
            file.setId(fileIds.incrementAndGet());
            fileRows.add(file);
            return 1;
        });
        when(fileMapper.updateById(any(EduCourseTemplateFile.class))).thenAnswer(invocation -> {
            EduCourseTemplateFile incoming = invocation.getArgument(0);
            fileRows.removeIf(file -> file.getId().equals(incoming.getId()));
            fileRows.add(copy(incoming));
            return 1;
        });
        when(fileMapper.deleteById(any(Serializable.class))).thenAnswer(invocation -> {
            Long id = ((Number) invocation.getArgument(0)).longValue();
            return fileRows.removeIf(file -> file.getId().equals(id)) ? 1 : 0;
        });
        when(fileMapper.refreshCounters(any())).thenAnswer(invocation -> {
            if (template == null) {
                return 0;
            }
            List<EduCourseTemplateFile> rows = filesOf(template.getId());
            template.setFileCount(rows.size());
            template.setTotalBytes(rows.stream().mapToLong(file -> file.getSizeBytes()).sum());
            return 1;
        });
    }

    @Test
    @DisplayName("未配置模板的课程返回空骨架且不泄露他人模板")
    void detailWithoutTemplateReturnsEmptySkeleton() {
        CourseTemplateDTO dto = service.detail(3L);

        assertThat(dto.getId()).isNull();
        assertThat(dto.getCourseId()).isEqualTo(3L);
        assertThat(dto.getEntryPath()).isEqualTo("index.html");
        assertThat(dto.getFileCount()).isZero();
        assertThat(dto.getFiles()).isEmpty();
        verify(courseService).assertCourseManageable(3L);
    }

    @Test
    @DisplayName("压缩包剥离共同顶层目录并忽略隐藏文件与依赖目录")
    void importArchiveStripsCommonRootAndIgnoresNoise() throws IOException {
        byte[] zip = zipOf(
                "demo/index.html", "<html>case</html>",
                "demo/js/app.js", "console.log(1)",
                "demo/logo.png", "\u0000PNG\u0000",
                "demo/.eslintrc", "{}",
                "demo/node_modules/react/index.js", "whatever");

        service.importArchive(3L, new MockMultipartFile("file", "demo.zip", "application/zip", zip), false);

        assertThat(paths()).containsExactly("index.html", "js/app.js", "logo.png");
        assertThat(template.getEntryPath()).isEqualTo("index.html");
        assertThat(template.getFileCount()).isEqualTo(3);
        assertThat(binaryOf("logo.png")).isTrue();
        assertThat(binaryOf("index.html")).isFalse();
    }

    @Test
    @DisplayName("压缩包越界路径直接拒绝，不写入任何文件")
    void importArchiveRejectsTraversalPath() throws IOException {
        byte[] zip = zipOf("../../etc/passwd", "secret");

        assertThatThrownBy(() -> service.importArchive(3L,
                new MockMultipartFile("file", "bad.zip", "application/zip", zip), false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("文件路径非法");
        assertThat(fileRows).isEmpty();
    }

    @Test
    @DisplayName("同名文件默认拒绝覆盖，勾选覆盖后原记录就地更新")
    void duplicateUploadNeedsOverwriteAndKeepsRowIdentity() {
        service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "index.html", "text/html",
                        "<html>v1</html>".getBytes(StandardCharsets.UTF_8))), false);
        Long originalId = fileRows.get(0).getId();

        assertThatThrownBy(() -> service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "index.html", "text/html",
                        "<html>v2</html>".getBytes(StandardCharsets.UTF_8))), false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已存在同名文件");

        service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "index.html", "text/html",
                        "<html>v2</html>".getBytes(StandardCharsets.UTF_8))), true);

        assertThat(fileRows).hasSize(1);
        assertThat(fileRows.get(0).getId()).isEqualTo(originalId);
        assertThat(new String(fileRows.get(0).getContent(), StandardCharsets.UTF_8))
                .isEqualTo("<html>v2</html>");
    }

    @Test
    @DisplayName("入口文件随文件集合自愈：缺失时取首个，清空后回退默认")
    void entryPathResyncsAfterDelete() {
        service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "main.js", "text/javascript",
                        "console.log(1)".getBytes(StandardCharsets.UTF_8)),
                new MockMultipartFile("files", "style.css", "text/css", "body{}".getBytes(StandardCharsets.UTF_8))),
                false);
        assertThat(template.getEntryPath()).isEqualTo("main.js");

        service.update(3L, updateRequest("style.css", null));
        assertThat(template.getEntryPath()).isEqualTo("style.css");

        Long mainId = idOf("main.js");
        service.deleteFile(3L, mainId);
        assertThat(template.getEntryPath()).isEqualTo("style.css");

        service.deleteFile(3L, idOf("style.css"));
        assertThat(template.getEntryPath()).isEqualTo("index.html");
        assertThat(template.getFileCount()).isZero();
    }

    @Test
    @DisplayName("入口文件必须存在于模板内")
    void updateRejectsEntryOutsideTemplate() {
        service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "index.html", "text/html",
                        "<html></html>".getBytes(StandardCharsets.UTF_8))), false);

        assertThatThrownBy(() -> service.update(3L, updateRequest("missing.html", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("入口文件不在模板内");
    }

    @Test
    @DisplayName("二进制资源只能下载，文本文件在线保存后同步字节")
    void binaryStaysReadOnlyAndTextSaveUpdatesSize() {
        service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "app.js", "text/javascript",
                        "var a=1;".getBytes(StandardCharsets.UTF_8)),
                new MockMultipartFile("files", "logo.png", "image/png",
                        new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0})), false);
        Long pngId = idOf("logo.png");
        long pngSize = fileRows.get(indexOf("logo.png")).getSizeBytes();

        CourseTemplateFileSaveRequest save = new CourseTemplateFileSaveRequest();
        save.setContent("var a=2;console.log(a);");
        assertThatThrownBy(() -> service.saveFile(3L, pngId, save))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不支持在线编辑");

        service.saveFile(3L, idOf("app.js"), save);

        assertThat(new String(fileRows.get(indexOf("app.js")).getContent(), StandardCharsets.UTF_8))
                .isEqualTo("var a=2;console.log(a);");
        assertThat(template.getTotalBytes())
                .isEqualTo(pngSize + save.getContent().length());
    }

    @Test
    @DisplayName("单文件超过上限时整批拒绝")
    void oversizedSingleFileIsRejected() {
        properties.setMaxFileBytes(8);

        assertThatThrownBy(() -> service.uploadFiles(3L, List.of(
                new MockMultipartFile("files", "big.js", "text/javascript",
                        "0123456789".getBytes(StandardCharsets.UTF_8))), false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("单文件上限");
        assertThat(fileRows).isEmpty();
    }

    @Test
    @DisplayName("播种只取启用模板的文件，课程 ID 缺失时返回空")
    void seedFilesMapsEnabledTemplateRows() {
        SeedRow row = new SeedRow();
        row.setFilePath("index.html");
        row.setContent("<html>case</html>".getBytes(StandardCharsets.UTF_8));
        row.setIsBinary(false);
        when(fileMapper.selectSeedFiles(3L)).thenReturn(List.of(row));

        List<SeedFile> seeds = service.seedFiles(3L);

        assertThat(seeds).hasSize(1);
        assertThat(seeds.get(0).path()).isEqualTo("index.html");
        assertThat(new String(seeds.get(0).content(), StandardCharsets.UTF_8))
                .isEqualTo("<html>case</html>");
        assertThat(service.seedFiles(null)).isEmpty();
    }

    private List<EduCourseTemplateFile> filesOf(Long templateId) {
        return fileRows.stream().filter(file -> Objects.equals(file.getTemplateId(), templateId)).toList();
    }

    private List<String> paths() {
        return fileRows.stream().map(EduCourseTemplateFile::getFilePath).toList();
    }

    private Long idOf(String path) {
        return fileRows.get(indexOf(path)).getId();
    }

    private int indexOf(String path) {
        for (int i = 0; i < fileRows.size(); i++) {
            if (fileRows.get(i).getFilePath().equals(path)) {
                return i;
            }
        }
        throw new AssertionError("模板文件不存在：" + path);
    }

    private boolean binaryOf(String path) {
        return Boolean.TRUE.equals(fileRows.get(indexOf(path)).getIsBinary());
    }

    private static CourseTemplateUpdateRequest updateRequest(String entryPath, Integer status) {
        CourseTemplateUpdateRequest request = new CourseTemplateUpdateRequest();
        request.setEntryPath(entryPath);
        request.setStatus(status);
        return request;
    }

    private static EduCourseTemplateFile copy(EduCourseTemplateFile source) {
        EduCourseTemplateFile copy = new EduCourseTemplateFile();
        copy.setId(source.getId());
        copy.setTemplateId(source.getTemplateId());
        copy.setFilePath(source.getFilePath());
        copy.setContent(source.getContent());
        copy.setSizeBytes(source.getSizeBytes());
        copy.setIsBinary(source.getIsBinary());
        return copy;
    }

    private static FileMetaRow toMeta(EduCourseTemplateFile file) {
        FileMetaRow row = new FileMetaRow();
        row.setId(file.getId());
        row.setFilePath(file.getFilePath());
        row.setSizeBytes(file.getSizeBytes());
        row.setIsBinary(file.getIsBinary());
        return row;
    }

    private static byte[] zipOf(String... pathAndContent) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            for (int i = 0; i < pathAndContent.length; i += 2) {
                zip.putNextEntry(new ZipEntry(pathAndContent[i]));
                zip.write(pathAndContent[i + 1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }
}
