package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduCourseTemplate;
import io.github.kevin.codify.entity.EduCourseTemplateFile;
import io.github.kevin.codify.mapper.EduCourseTemplateFileMapper;
import io.github.kevin.codify.mapper.EduCourseTemplateMapper;
import io.github.kevin.codify.mapper.projection.CourseTemplateProjection.FileMetaRow;
import io.github.kevin.codify.mapper.projection.CourseTemplateProjection.SeedRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.service.CourseTemplateService;
import io.github.kevin.codify.workspace.CourseTemplateProperties;
import io.github.kevin.codify.workspace.WorkspacePathUtils;
import io.github.kevin.codify.web.dto.req.CourseTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.CourseTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.CourseTemplateDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileContentDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileDTO;
import io.github.kevin.codify.web.dto.resp.CourseTemplateFileDownloadDTO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 课程案例模板业务实现（一课一套，内容存库）。
 *
 * <p>写路径要点：
 * <ul>
 *   <li>课程管理权先于任何读写（{@link CourseService#assertCourseManageable(Long)}）；</li>
 *   <li>文件路径复用工作区规则 {@link WorkspacePathUtils}，模板落盘与工作区越界判定同一套；</li>
 *   <li>文件数、单文件与整套总字节三重限量，压缩比 zip 炸弹在解压过程中即时判停；</li>
 *   <li>计数与入口文件在每次文件变更后由 SQL 汇总同步，避免与管理页显示漂移。</li>
 * </ul>
 */
@Slf4j
@Service
public class CourseTemplateServiceImpl implements CourseTemplateService {

    private static final String DEFAULT_ENTRY_PATH = "index.html";
    /** 依赖与版本库目录不进模板：整包上传时它们会挤占配额却毫无教学价值。 */
    private static final List<String> IGNORED_DIR_SEGMENTS = List.of("node_modules", ".git", "__MACOSX");
    private static final List<String> IGNORED_FILE_NAMES = List.of(".ds_store", "thumbs.db", "desktop.ini");

    private final EduCourseTemplateMapper templateMapper;
    private final EduCourseTemplateFileMapper fileMapper;
    private final CourseService courseService;
    private final CourseTemplateProperties properties;

    public CourseTemplateServiceImpl(EduCourseTemplateMapper templateMapper,
                                     EduCourseTemplateFileMapper fileMapper,
                                     CourseService courseService,
                                     CourseTemplateProperties properties) {
        this.templateMapper = templateMapper;
        this.fileMapper = fileMapper;
        this.courseService = courseService;
        this.properties = properties;
    }

    /** 解析后的待写入文件。 */
    private record ParsedFile(String path, byte[] content, boolean binary) {
    }

    // ==================== 读 ====================

    @Override
    @Transactional(readOnly = true)
    public CourseTemplateDTO detail(Long courseId) {
        courseService.assertCourseManageable(courseId);
        EduCourseTemplate template = findTemplate(courseId);
        CourseTemplateDTO dto = new CourseTemplateDTO();
        dto.setCourseId(courseId);
        dto.setStatus(template == null || template.getStatus() == null ? 1 : template.getStatus());
        dto.setEntryPath(template == null || template.getEntryPath() == null
                ? DEFAULT_ENTRY_PATH : template.getEntryPath());
        dto.setFileCount(template == null || template.getFileCount() == null ? 0 : template.getFileCount());
        dto.setTotalBytes(template == null || template.getTotalBytes() == null ? 0L : template.getTotalBytes());
        dto.setUpdatedAt(template == null ? null : template.getUpdatedAt());
        if (template == null) {
            dto.setFiles(List.of());
            return dto;
        }
        dto.setId(template.getId());
        dto.setFiles(fileMapper.selectMetadata(template.getId()).stream()
                .map(CourseTemplateServiceImpl::toFileDTO)
                .toList());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public CourseTemplateFileContentDTO readFile(Long courseId, Long fileId) {
        courseService.assertCourseManageable(courseId);
        EduCourseTemplateFile file = requireFile(requireTemplate(courseId).getId(), fileId);
        CourseTemplateFileContentDTO dto = new CourseTemplateFileContentDTO();
        dto.setFileId(file.getId());
        dto.setPath(file.getFilePath());
        byte[] content = file.getContent() == null ? new byte[0] : file.getContent();
        boolean binary = Boolean.TRUE.equals(file.getIsBinary()) || !isUtf8Text(content);
        dto.setBinary(binary);
        dto.setContent(binary ? null : new String(content, StandardCharsets.UTF_8));
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public CourseTemplateFileDownloadDTO downloadFile(Long courseId, Long fileId) {
        courseService.assertCourseManageable(courseId);
        EduCourseTemplateFile file = requireFile(requireTemplate(courseId).getId(), fileId);
        CourseTemplateFileDownloadDTO dto = new CourseTemplateFileDownloadDTO();
        String path = file.getFilePath();
        dto.setFilename(path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path);
        dto.setContent(file.getContent() == null ? new byte[0] : file.getContent());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeedFile> seedFiles(Long courseId) {
        if (courseId == null) {
            return List.of();
        }
        List<SeedFile> files = new ArrayList<>();
        for (SeedRow row : fileMapper.selectSeedFiles(courseId)) {
            if (row.getFilePath() == null || row.getFilePath().isBlank()) {
                continue;
            }
            files.add(new SeedFile(row.getFilePath(),
                    row.getContent() == null ? new byte[0] : row.getContent()));
        }
        return files;
    }

    @Override
    @Transactional(readOnly = true)
    public String entryPathOfCourse(Long courseId) {
        if (courseId == null) {
            return null;
        }
        // 只读入口路径：调用方（学生 workspace 接口）已做课程访问校验，这里不查模板内容、
        // 也不做教师管理权校验；仅取 status=1 的启用模板。
        EduCourseTemplate template = templateMapper.selectOne(new LambdaQueryWrapper<EduCourseTemplate>()
                .eq(EduCourseTemplate::getCourseId, courseId)
                .eq(EduCourseTemplate::getStatus, 1)
                .orderByAsc(EduCourseTemplate::getId)
                .last("LIMIT 1"));
        return template == null ? null : template.getEntryPath();
    }

    // ==================== 写 ====================

    @Override
    @Transactional
    public void update(Long courseId, CourseTemplateUpdateRequest request) {
        courseService.assertCourseManageable(courseId);
        boolean hasEntry = request.getEntryPath() != null && !request.getEntryPath().isBlank();
        if (!hasEntry && request.getStatus() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "没有需要更新的模板字段");
        }
        EduCourseTemplate template = requireTemplate(courseId);
        List<String> paths = filePaths(template.getId());
        if (paths.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "模板内没有文件，请先上传案例代码");
        }
        if (request.getStatus() != null) {
            template.setStatus(request.getStatus());
        }
        if (hasEntry) {
            String entry = normalizePath(request.getEntryPath());
            if (!paths.contains(entry)) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "入口文件不在模板内：" + entry);
            }
            template.setEntryPath(entry);
        }
        templateMapper.updateById(template);
    }

    @Override
    @Transactional
    public void uploadFiles(Long courseId, List<MultipartFile> files, boolean overwrite) {
        courseService.assertCourseManageable(courseId);
        if (files == null || files.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请选择要上传的文件");
        }
        List<ParsedFile> parsed = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            parsed.add(parse(file.getOriginalFilename(), readBytes(file)));
        }
        if (parsed.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "上传的文件均为空，未写入模板");
        }
        store(courseId, parsed, overwrite);
    }

    @Override
    @Transactional
    public void importArchive(Long courseId, MultipartFile archive, boolean overwrite) {
        courseService.assertCourseManageable(courseId);
        if (archive == null || archive.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请选择要导入的 zip 包");
        }
        String name = archive.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "仅支持 zip 压缩包");
        }
        store(courseId, parseArchive(readBytes(archive)), overwrite);
    }

    @Override
    @Transactional
    public void saveFile(Long courseId, Long fileId, CourseTemplateFileSaveRequest request) {
        courseService.assertCourseManageable(courseId);
        EduCourseTemplate template = requireTemplate(courseId);
        EduCourseTemplateFile file = requireFile(template.getId(), fileId);
        if (Boolean.TRUE.equals(file.getIsBinary())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "二进制资源不支持在线编辑，请上传同名文件覆盖");
        }
        byte[] content = request.getContent().getBytes(StandardCharsets.UTF_8);
        if (content.length > properties.getMaxFileBytes()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "文件超过单文件上限 " + mb(properties.getMaxFileBytes()));
        }
        file.setContent(content);
        file.setSizeBytes(content.length);
        file.setIsBinary(!isUtf8Text(content));
        fileMapper.updateById(file);
        syncCountersAndEntry(template.getId());
    }

    @Override
    @Transactional
    public void deleteFile(Long courseId, Long fileId) {
        courseService.assertCourseManageable(courseId);
        EduCourseTemplate template = requireTemplate(courseId);
        EduCourseTemplateFile file = requireFile(template.getId(), fileId);
        fileMapper.deleteById(file.getId());
        syncCountersAndEntry(template.getId());
    }

    @Override
    @Transactional
    public void delete(Long courseId) {
        courseService.assertCourseManageable(courseId);
        EduCourseTemplate template = findTemplate(courseId);
        if (template == null) {
            return;
        }
        fileMapper.delete(new LambdaQueryWrapper<EduCourseTemplateFile>()
                .eq(EduCourseTemplateFile::getTemplateId, template.getId()));
        templateMapper.deleteById(template.getId());
        log.info("课程案例模板已删除：courseId={} templateId={}", courseId, template.getId());
    }

    // ==================== 内部 ====================

    private void store(Long courseId, List<ParsedFile> incoming, boolean overwrite) {
        Map<String, ParsedFile> byPath = new LinkedHashMap<>();
        for (ParsedFile file : incoming) {
            if (byPath.putIfAbsent(file.path(), file) != null) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "存在同名文件：" + file.path());
            }
        }
        EduCourseTemplate template = findOrCreateTemplate(courseId);
        Map<String, FileMetaRow> existing = new LinkedHashMap<>();
        for (FileMetaRow row : fileMapper.selectMetadata(template.getId())) {
            existing.put(row.getFilePath(), row);
        }

        if (!overwrite) {
            List<String> conflicts = byPath.keySet().stream().filter(existing::containsKey).toList();
            if (!conflicts.isEmpty()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "已存在同名文件：" + String.join("、", conflicts) + "（可勾选覆盖导入）");
            }
        }

        Set<String> finalPaths = new HashSet<>(existing.keySet());
        finalPaths.addAll(byPath.keySet());
        if (finalPaths.size() > properties.getMaxFiles()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "模板文件数超过上限 " + properties.getMaxFiles() + " 个");
        }
        long total = 0L;
        for (Map.Entry<String, FileMetaRow> row : existing.entrySet()) {
            if (byPath.containsKey(row.getKey())) {
                continue;
            }
            total += row.getValue().getSizeBytes() == null ? 0 : row.getValue().getSizeBytes();
        }
        for (ParsedFile file : byPath.values()) {
            total += file.content().length;
        }
        if (total > properties.getMaxTotalBytes()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "模板总大小超过上限 " + mb(properties.getMaxTotalBytes()) + "，当前 " + mb(total));
        }

        for (ParsedFile file : byPath.values()) {
            FileMetaRow prior = existing.get(file.path());
            EduCourseTemplateFile entity = new EduCourseTemplateFile();
            entity.setTemplateId(template.getId());
            entity.setFilePath(file.path());
            entity.setContent(file.content());
            entity.setSizeBytes(file.content().length);
            entity.setIsBinary(file.binary());
            if (prior == null) {
                fileMapper.insert(entity);
            } else {
                entity.setId(prior.getId());
                fileMapper.updateById(entity);
            }
        }
        syncCountersAndEntry(template.getId());
    }

    /** 汇总回写文件数与总字节，并把失效的入口文件指回 index.html 或首个文件。 */
    private void syncCountersAndEntry(Long templateId) {
        fileMapper.refreshCounters(templateId);
        EduCourseTemplate template = templateMapper.selectById(templateId);
        if (template == null) {
            return;
        }
        List<String> paths = filePaths(templateId);
        String entry = template.getEntryPath();
        if (paths.isEmpty()) {
            if (!DEFAULT_ENTRY_PATH.equals(entry)) {
                template.setEntryPath(DEFAULT_ENTRY_PATH);
                templateMapper.updateById(template);
            }
            return;
        }
        if (entry == null || entry.isBlank() || !paths.contains(entry)) {
            template.setEntryPath(paths.contains(DEFAULT_ENTRY_PATH)
                    ? DEFAULT_ENTRY_PATH : paths.get(0));
            templateMapper.updateById(template);
        }
    }

    private List<String> filePaths(Long templateId) {
        return fileMapper.selectMetadata(templateId).stream().map(FileMetaRow::getFilePath).toList();
    }

    private EduCourseTemplate findTemplate(Long courseId) {
        return templateMapper.selectOne(new LambdaQueryWrapper<EduCourseTemplate>()
                .eq(EduCourseTemplate::getCourseId, courseId)
                .orderByAsc(EduCourseTemplate::getId)
                .last("LIMIT 1"));
    }

    private EduCourseTemplate requireTemplate(Long courseId) {
        EduCourseTemplate template = findTemplate(courseId);
        if (template == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "该课程尚未配置案例模板");
        }
        return template;
    }

    private EduCourseTemplate findOrCreateTemplate(Long courseId) {
        EduCourseTemplate existing = findTemplate(courseId);
        if (existing != null) {
            return existing;
        }
        EduCourseTemplate template = new EduCourseTemplate();
        template.setCourseId(courseId);
        template.setEntryPath(DEFAULT_ENTRY_PATH);
        template.setStatus(1);
        template.setFileCount(0);
        template.setTotalBytes(0L);
        template.setCreatedBy(currentUserId());
        try {
            templateMapper.insert(template);
            return template;
        } catch (DuplicateKeyException e) {
            // 同一课程并发首次上传：唯一键兜底后改用已存在的模板行
            EduCourseTemplate raced = findTemplate(courseId);
            if (raced == null) {
                throw e;
            }
            return raced;
        }
    }

    private EduCourseTemplateFile requireFile(Long templateId, Long fileId) {
        EduCourseTemplateFile file = fileMapper.selectById(fileId);
        if (file == null || !templateId.equals(file.getTemplateId())) {
            throw new BusinessException(ApiCode.NOT_FOUND, "模板文件不存在");
        }
        return file;
    }

    private ParsedFile parse(String rawPath, byte[] content) {
        String path = normalizePath(rawPath);
        if (content.length > properties.getMaxFileBytes()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    path + " 超过单文件上限 " + mb(properties.getMaxFileBytes()));
        }
        return new ParsedFile(path, content, !isUtf8Text(content));
    }

    private String normalizePath(String rawPath) {
        String path;
        try {
            path = WorkspacePathUtils.normalizeAndValidate(rawPath == null ? "" : rawPath.trim());
        } catch (BusinessException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径非法：" + rawPath);
        }
        if (path.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径为空");
        }
        if (path.length() > 255) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径过长：" + path);
        }
        return path;
    }

    private List<ParsedFile> parseArchive(byte[] archive) {
        if (archive.length > properties.getMaxTotalBytes()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "压缩包超过 " + mb(properties.getMaxTotalBytes()) + " 上限");
        }
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long total = 0L;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                // Windows 资源管理器打包常用反斜杠分隔，先归一化再判忽略与越界
                String name = entry.getName().replace('\\', '/');
                // 越界路径必须显式拒绝（而不是被忽略规则静默吞掉），否则会在后续解析时被丢弃
                if (isTraversalEntry(name)) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径非法：" + name);
                }
                if (isIgnoredEntry(name)) {
                    continue;
                }
                byte[] bytes = zip.readAllBytes();
                if (bytes.length > properties.getMaxFileBytes()) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            name + " 超过单文件上限 " + mb(properties.getMaxFileBytes()));
                }
                if (entries.putIfAbsent(name, bytes) != null) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR, "压缩包内存在同名文件：" + name);
                }
                total += bytes.length;
                if (total > properties.getMaxTotalBytes()) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "解压后总大小超过上限 " + mb(properties.getMaxTotalBytes()));
                }
                if (entries.size() > properties.getMaxFiles()) {
                    throw new BusinessException(ApiCode.VALIDATION_ERROR,
                            "文件数超过上限 " + properties.getMaxFiles() + " 个");
                }
            }
        } catch (IOException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "压缩包解析失败：" + e.getMessage());
        }
        if (entries.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "压缩包内没有可用文件（隐藏文件、node_modules 等已忽略）");
        }
        String root = commonRoot(entries.keySet());
        List<ParsedFile> parsed = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            String path = root == null ? entry.getKey() : entry.getKey().substring(root.length());
            parsed.add(parse(path, entry.getValue()));
        }
        return parsed;
    }

    /** 打包时整目录压缩会带一个共同顶层目录，剥掉它才能让学生进入工作区就看到 index.html。 */
    private static String commonRoot(Set<String> names) {
        String shared = null;
        for (String name : names) {
            int slash = name.indexOf('/');
            if (slash < 0) {
                return null;
            }
            String head = name.substring(0, slash + 1);
            if (shared == null) {
                shared = head;
            } else if (!shared.equals(head)) {
                return null;
            }
        }
        return shared;
    }

    /** 绝对路径、盘符或含 {@code ..} 段的压缩包条目一律视为越界。 */
    private static boolean isTraversalEntry(String name) {
        if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
            return true;
        }
        for (String segment : name.split("/")) {
            if ("..".equals(segment)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIgnoredEntry(String name) {
        for (String segment : name.toLowerCase(Locale.ROOT).split("/")) {
            if (segment.isEmpty()) {
                continue;
            }
            if (IGNORED_DIR_SEGMENTS.contains(segment) || IGNORED_FILE_NAMES.contains(segment)
                    || segment.startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    /** 严格 UTF-8 判定文本；含 NUL 或非法序列的文件按二进制资源处理（编辑器只读，仍可下载）。 */
    private static boolean isUtf8Text(byte[] bytes) {
        for (byte value : bytes) {
            if (value == 0) {
                return false;
            }
        }
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            decoder.decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "读取上传文件失败：" + e.getMessage());
        }
    }

    private static String mb(long bytes) {
        return Math.max(1, Math.round(bytes / 1024.0 / 1024.0)) + "MB";
    }

    private static CourseTemplateFileDTO toFileDTO(FileMetaRow row) {
        CourseTemplateFileDTO dto = new CourseTemplateFileDTO();
        dto.setId(row.getId());
        dto.setPath(row.getFilePath());
        dto.setSizeBytes(row.getSizeBytes() == null ? 0 : row.getSizeBytes());
        dto.setBinary(Boolean.TRUE.equals(row.getIsBinary()));
        dto.setUpdatedAt(row.getUpdatedAt());
        return dto;
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }
}
