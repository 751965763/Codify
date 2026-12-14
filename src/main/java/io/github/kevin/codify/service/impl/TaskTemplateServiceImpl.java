package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.EduTaskTemplate;
import io.github.kevin.codify.entity.EduTaskTemplateFile;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.EduTaskTemplateFileMapper;
import io.github.kevin.codify.mapper.EduTaskTemplateMapper;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.projection.TaskTemplateProjection.FileMetaRow;
import io.github.kevin.codify.mapper.projection.TaskTemplateProjection.SeedRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.service.TaskTemplateService;
import io.github.kevin.codify.workspace.CourseTemplateProperties;
import io.github.kevin.codify.workspace.WorkspacePathUtils;
import io.github.kevin.codify.web.dto.req.TaskTemplateFileSaveRequest;
import io.github.kevin.codify.web.dto.req.TaskTemplateUpdateRequest;
import io.github.kevin.codify.web.dto.resp.TaskTemplateAvailableDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileContentDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateFileDownloadDTO;
import io.github.kevin.codify.web.dto.resp.TaskTemplateQuestionOptionDTO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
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
 * 作业 / 上机题代码模板业务实现（一个对象一套，内容存库）。
 *
 * <p>写路径要点与课程模板一致：管理权先于任何读写；文件路径复用工作区规则；文件数、
 * 单文件与整套总字节三重限量，zip 炸弹在解压过程中即时判停；计数与入口文件在每次
 * 文件变更后由 SQL 汇总同步。
 */
@Slf4j
@Service
public class TaskTemplateServiceImpl implements TaskTemplateService {

    private static final String DEFAULT_ENTRY_PATH = "index.html";
    /** 依赖与版本库目录不进模板：整包上传时它们会挤占配额却毫无教学价值。 */
    private static final List<String> IGNORED_DIR_SEGMENTS = List.of("node_modules", ".git", "__MACOSX");
    private static final List<String> IGNORED_FILE_NAMES = List.of(".ds_store", "thumbs.db", "desktop.ini");

    private final EduTaskTemplateMapper templateMapper;
    private final EduTaskTemplateFileMapper fileMapper;
    private final EduAssignmentMapper assignmentMapper;
    private final ExamQuestionMapper examQuestionMapper;
    private final CourseService courseService;
    private final CourseTemplateProperties properties;

    public TaskTemplateServiceImpl(EduTaskTemplateMapper templateMapper,
                                   EduTaskTemplateFileMapper fileMapper,
                                   EduAssignmentMapper assignmentMapper,
                                   ExamQuestionMapper examQuestionMapper,
                                   CourseService courseService,
                                   CourseTemplateProperties properties) {
        this.templateMapper = templateMapper;
        this.fileMapper = fileMapper;
        this.assignmentMapper = assignmentMapper;
        this.examQuestionMapper = examQuestionMapper;
        this.courseService = courseService;
        this.properties = properties;
    }

    /** 解析后的待写入文件。 */
    private record ParsedFile(String path, byte[] content, boolean binary) {
    }

    // ==================== 管理权校验 ====================

    /**
     * 管理权校验：ASSIGNMENT 经作业查课程后走课程管理权；QUESTION 只确认题目存在。
     * 教师 / 超管角色由 Controller 的 {@code edu:course-template:*} 权限码统一约束。
     */
    private void assertManageable(String ownerType, Long ownerId) {
        validateOwnerType(ownerType);
        if (ownerId == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "对象 ID 不能为空");
        }
        if (OWNER_ASSIGNMENT.equals(ownerType)) {
            EduAssignment assignment = assignmentMapper.selectById(ownerId);
            if (assignment == null) {
                throw new BusinessException(ApiCode.NOT_FOUND, "作业不存在");
            }
            courseService.assertCourseManageable(assignment.getCourseId());
            return;
        }
        if (examQuestionMapper.selectById(ownerId) == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "题目不存在");
        }
    }

    private static void validateOwnerType(String ownerType) {
        if (!OWNER_ASSIGNMENT.equals(ownerType) && !OWNER_QUESTION.equals(ownerType)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "模板对象类型非法：" + ownerType);
        }
    }

    // ==================== 读 ====================

    @Override
    @Transactional(readOnly = true)
    public TaskTemplateDTO detail(String ownerType, Long ownerId) {
        assertManageable(ownerType, ownerId);
        EduTaskTemplate template = findTemplate(ownerType, ownerId);
        TaskTemplateDTO dto = new TaskTemplateDTO();
        dto.setOwnerType(ownerType);
        dto.setOwnerId(ownerId);
        dto.setConfigured(template != null);
        dto.setStatus(template == null ? 0 : (template.getStatus() == null ? 1 : template.getStatus()));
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
                .map(TaskTemplateServiceImpl::toFileDTO)
                .toList());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public TaskTemplateFileContentDTO readFile(String ownerType, Long ownerId, Long fileId) {
        assertManageable(ownerType, ownerId);
        EduTaskTemplateFile file = requireFile(requireTemplate(ownerType, ownerId).getId(), fileId);
        TaskTemplateFileContentDTO dto = new TaskTemplateFileContentDTO();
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
    public TaskTemplateFileDownloadDTO downloadFile(String ownerType, Long ownerId, Long fileId) {
        assertManageable(ownerType, ownerId);
        EduTaskTemplateFile file = requireFile(requireTemplate(ownerType, ownerId).getId(), fileId);
        TaskTemplateFileDownloadDTO dto = new TaskTemplateFileDownloadDTO();
        String path = file.getFilePath();
        dto.setFilename(path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path);
        dto.setContent(file.getContent() == null ? new byte[0] : file.getContent());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeedFile> seedFiles(String ownerType, Long ownerId) {
        validateOwnerType(ownerType);
        if (ownerId == null) {
            return List.of();
        }
        List<SeedFile> files = new ArrayList<>();
        for (SeedRow row : fileMapper.selectSeedFiles(ownerType, ownerId)) {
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
    public String entryPathOf(String ownerType, Long ownerId) {
        validateOwnerType(ownerType);
        if (ownerId == null) {
            return null;
        }
        // 只读入口路径：调用方（学生 workspace 接口）已做访问校验，这里只读 status=1 的启用模板。
        EduTaskTemplate template = templateMapper.selectOne(new LambdaQueryWrapper<EduTaskTemplate>()
                .eq(EduTaskTemplate::getOwnerType, ownerType)
                .eq(EduTaskTemplate::getOwnerId, ownerId)
                .eq(EduTaskTemplate::getStatus, 1)
                .orderByAsc(EduTaskTemplate::getId)
                .last("LIMIT 1"));
        return template == null ? null : template.getEntryPath();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskTemplateAvailableDTO> available(Long courseId) {
        if (courseId == null) {
            return List.of();
        }
        // 学生侧下拉：先校验当前用户可访问该课程，避免越权枚举其它课程的作业标题。
        courseService.assertCourseAccess(courseId);
        List<TaskTemplateAvailableDTO> result = new ArrayList<>();

        // 作业：仅本课程的作业；上机题是全局题库，取所有有启用模板的题目。
        List<EduAssignment> assignments = assignmentMapper.selectList(
                new LambdaQueryWrapper<EduAssignment>().eq(EduAssignment::getCourseId, courseId));
        Map<Long, String> assignmentLabels = new LinkedHashMap<>();
        for (EduAssignment assignment : assignments) {
            if (assignment.getId() != null) {
                assignmentLabels.put(assignment.getId(), assignment.getTitle());
            }
        }
        if (!assignmentLabels.isEmpty()) {
            for (EduTaskTemplate template : enabledTemplates(OWNER_ASSIGNMENT, assignmentLabels.keySet())) {
                result.add(new TaskTemplateAvailableDTO(OWNER_ASSIGNMENT, template.getOwnerId(),
                        label(assignmentLabels.get(template.getOwnerId()), template.getOwnerId()),
                        template.getEntryPath()));
            }
        }

        List<EduTaskTemplate> questionTemplates = templateMapper.selectList(
                new LambdaQueryWrapper<EduTaskTemplate>()
                        .eq(EduTaskTemplate::getOwnerType, OWNER_QUESTION)
                        .eq(EduTaskTemplate::getStatus, 1)
                        .orderByAsc(EduTaskTemplate::getOwnerId));
        if (!questionTemplates.isEmpty()) {
            Set<Long> questionIds = new HashSet<>();
            for (EduTaskTemplate template : questionTemplates) {
                questionIds.add(template.getOwnerId());
            }
            Map<Long, String> questionLabels = new LinkedHashMap<>();
            for (ExamQuestion question : examQuestionMapper.selectList(
                    new LambdaQueryWrapper<ExamQuestion>().in(ExamQuestion::getId, questionIds))) {
                questionLabels.put(question.getId(),
                        question.getTitle() == null ? question.getName() : question.getTitle());
            }
            for (EduTaskTemplate template : questionTemplates) {
                result.add(new TaskTemplateAvailableDTO(OWNER_QUESTION, template.getOwnerId(),
                        label(questionLabels.get(template.getOwnerId()), template.getOwnerId()),
                        template.getEntryPath()));
            }
        }
        result.sort(Comparator.comparing(TaskTemplateAvailableDTO::ownerType)
                .thenComparing(TaskTemplateAvailableDTO::ownerId));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TaskTemplateQuestionOptionDTO> questionOptions() {
        // 只取下拉展示所需字段，避免把参考答案、客观题选项带出到模板管理页
        return examQuestionMapper.selectList(new LambdaQueryWrapper<ExamQuestion>()
                        .select(ExamQuestion::getId, ExamQuestion::getName, ExamQuestion::getTitle)
                        .orderByAsc(ExamQuestion::getId))
                .stream()
                .map(question -> new TaskTemplateQuestionOptionDTO(
                        question.getId(), question.getName(), question.getTitle()))
                .toList();
    }

    private List<EduTaskTemplate> enabledTemplates(String ownerType, Set<Long> ownerIds) {
        return templateMapper.selectList(new LambdaQueryWrapper<EduTaskTemplate>()
                .eq(EduTaskTemplate::getOwnerType, ownerType)
                .eq(EduTaskTemplate::getStatus, 1)
                .in(EduTaskTemplate::getOwnerId, ownerIds)
                .orderByAsc(EduTaskTemplate::getOwnerId));
    }

    private static String label(String title, Long ownerId) {
        return title == null || title.isBlank() ? String.valueOf(ownerId) : title;
    }

    // ==================== 写 ====================

    @Override
    @Transactional
    public void update(String ownerType, Long ownerId, TaskTemplateUpdateRequest request) {
        assertManageable(ownerType, ownerId);
        boolean hasEntry = request.getEntryPath() != null && !request.getEntryPath().isBlank();
        if (!hasEntry && request.getStatus() == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "没有需要更新的模板字段");
        }
        EduTaskTemplate template = requireTemplate(ownerType, ownerId);
        List<String> paths = filePaths(template.getId());
        if (paths.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "模板内没有文件，请先上传代码");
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
    public void uploadFiles(String ownerType, Long ownerId, List<MultipartFile> files, boolean overwrite) {
        assertManageable(ownerType, ownerId);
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
        store(ownerType, ownerId, parsed, overwrite);
    }

    @Override
    @Transactional
    public void importArchive(String ownerType, Long ownerId, MultipartFile archive, boolean overwrite) {
        assertManageable(ownerType, ownerId);
        if (archive == null || archive.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请选择要导入的 zip 包");
        }
        String name = archive.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "仅支持 zip 压缩包");
        }
        store(ownerType, ownerId, parseArchive(readBytes(archive)), overwrite);
    }

    @Override
    @Transactional
    public void saveFile(String ownerType, Long ownerId, Long fileId, TaskTemplateFileSaveRequest request) {
        assertManageable(ownerType, ownerId);
        EduTaskTemplate template = requireTemplate(ownerType, ownerId);
        EduTaskTemplateFile file = requireFile(template.getId(), fileId);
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
    public void deleteFile(String ownerType, Long ownerId, Long fileId) {
        assertManageable(ownerType, ownerId);
        EduTaskTemplate template = requireTemplate(ownerType, ownerId);
        EduTaskTemplateFile file = requireFile(template.getId(), fileId);
        fileMapper.deleteById(file.getId());
        syncCountersAndEntry(template.getId());
    }

    @Override
    @Transactional
    public void delete(String ownerType, Long ownerId) {
        assertManageable(ownerType, ownerId);
        EduTaskTemplate template = findTemplate(ownerType, ownerId);
        if (template == null) {
            return;
        }
        fileMapper.delete(new LambdaQueryWrapper<EduTaskTemplateFile>()
                .eq(EduTaskTemplateFile::getTemplateId, template.getId()));
        templateMapper.deleteById(template.getId());
        log.info("作业/上机题模板已删除：ownerType={} ownerId={} templateId={}",
                ownerType, ownerId, template.getId());
    }

    // ==================== 内部 ====================

    private void store(String ownerType, Long ownerId, List<ParsedFile> incoming, boolean overwrite) {
        Map<String, ParsedFile> byPath = new LinkedHashMap<>();
        for (ParsedFile file : incoming) {
            if (byPath.putIfAbsent(file.path(), file) != null) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "存在同名文件：" + file.path());
            }
        }
        EduTaskTemplate template = findOrCreateTemplate(ownerType, ownerId);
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
            EduTaskTemplateFile entity = new EduTaskTemplateFile();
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
        EduTaskTemplate template = templateMapper.selectById(templateId);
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

    private EduTaskTemplate findTemplate(String ownerType, Long ownerId) {
        return templateMapper.selectOne(new LambdaQueryWrapper<EduTaskTemplate>()
                .eq(EduTaskTemplate::getOwnerType, ownerType)
                .eq(EduTaskTemplate::getOwnerId, ownerId)
                .orderByAsc(EduTaskTemplate::getId)
                .last("LIMIT 1"));
    }

    private EduTaskTemplate requireTemplate(String ownerType, Long ownerId) {
        EduTaskTemplate template = findTemplate(ownerType, ownerId);
        if (template == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "该对象尚未配置代码模板");
        }
        return template;
    }

    private EduTaskTemplate findOrCreateTemplate(String ownerType, Long ownerId) {
        EduTaskTemplate existing = findTemplate(ownerType, ownerId);
        if (existing != null) {
            return existing;
        }
        EduTaskTemplate template = new EduTaskTemplate();
        template.setOwnerType(ownerType);
        template.setOwnerId(ownerId);
        template.setEntryPath(DEFAULT_ENTRY_PATH);
        template.setStatus(1);
        template.setFileCount(0);
        template.setTotalBytes(0L);
        template.setCreatedBy(currentUserId());
        try {
            templateMapper.insert(template);
            return template;
        } catch (DuplicateKeyException e) {
            // 同一对象并发首次上传：唯一键兜底后改用已存在的模板行
            EduTaskTemplate raced = findTemplate(ownerType, ownerId);
            if (raced == null) {
                throw e;
            }
            return raced;
        }
    }

    private EduTaskTemplateFile requireFile(Long templateId, Long fileId) {
        EduTaskTemplateFile file = fileMapper.selectById(fileId);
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
                // 越界段必须先于隐藏文件规则判定，否则 ../ 会被静默忽略而丢失明确报错
                for (String segment : name.split("/")) {
                    if ("..".equals(segment)) {
                        throw new BusinessException(ApiCode.VALIDATION_ERROR, "文件路径非法：" + name);
                    }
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

    /** 打包时整目录压缩会带一个共同顶层目录，剥掉它才能让学生进入子目录就看到 index.html。 */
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

    private static TaskTemplateFileDTO toFileDTO(FileMetaRow row) {
        TaskTemplateFileDTO dto = new TaskTemplateFileDTO();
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
