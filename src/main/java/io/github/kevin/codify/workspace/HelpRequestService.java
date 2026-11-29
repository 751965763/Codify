package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.BrowserError;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.common.enums.HelpRequestStatus;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.entity.ShareLink;
import io.github.kevin.codify.entity.SysMessage;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.BrowserErrorMapper;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.SysMessageMapper;
import io.github.kevin.codify.mapper.SysOperationLogMapper;
import io.github.kevin.codify.entity.SysOperationLog;
import io.github.kevin.codify.web.dto.resp.HelpCreatedDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkDTO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 求助与分享服务（Sprint 5，FR-06）。
 *
 * <p>核心流程（AC-05：5 秒内拿到链接，同步打包小工作区足够）：
 * 采集（文件树+diff+错误+环境，FR-06-02/03/05）→ 脱敏（FR-06-06，二次确认预览）
 * → 掩码归档入对象存储（FR-06-07）→ 求助单 → 自动签发默认分享链接。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HelpRequestService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String SHORT_CODE_ALPHABET =
            "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // 去易混淆字符
    private static final int SHORT_CODE_LEN = 8;
    /** 单条求助单错误条数上限（SRS 11 章），超限按级别与去重截断。 */
    private static final int MAX_ERRORS = 200;

    private final HelpRequestMapper helpRequestMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final BrowserErrorMapper browserErrorMapper;
    private final CodeSubmissionMapper submissionMapper;
    private final SysMessageMapper messageMapper;
    private final SysOperationLogMapper operationLogMapper;
    private final WorkspaceService workspaceService;
    private final io.github.kevin.codify.service.CourseService courseService;
    private final SnapshotProperties snapshotProperties;
    private final WorkspaceProperties workspaceProperties;
    private final io.github.kevin.codify.service.SysConfigService sysConfigService;
    private final ApplicationEventPublisher eventPublisher;

    /** 分享链接 URL 模板（{code} 占位符）。 */
    @Value("${codify.share.url-template:http://localhost:8090/#/s/{code}}")
    private String shareUrlTemplate;

    /** 默认有效期（小时，FR-06-08；管理后台 sys_config 可覆盖）。 */
    @Value("${codify.share.default-expiry-hours:168}")
    private int defaultExpiryHours;

    // ===================== 采集与脱敏预览（FR-06-02/05/06） =====================

    /** 文件采集条目（masked/excluded 标记供二次确认）。 */
    public record FileEntry(String path, long size, String maskFlag) {
    }

    /** 二次确认预览（FR-06-06）。 */
    public record CollectPreview(List<FileEntry> files, int maskedCount, int excludedCount,
                                 List<ErrorItem> errors, String lastCommit, String diffSummary) {
    }

    /** 浏览器错误条目（FR-06-03）。 */
    public record ErrorItem(String type, String message, String filePath, Integer lineNo,
                            String level, String capturedAt) {
    }

    /**
     * 采集工作区上下文并返回脱敏预览（不落库；学生确认后才真正创建求助单）。
     */
    public CollectPreview collect(Long userId, Long workspaceId) {
        Workspace ws = workspaceService.getOwned(workspaceId, userId);
        Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
        List<FileEntry> files = new ArrayList<>();
        int masked = 0;
        int excluded = 0;
        try (var walk = Files.walk(workTree)) {
            List<Path> candidates = walk.filter(Files::isRegularFile)
                    .filter(p -> !isIgnoredPath(workTree, p))
                    .toList();
            long totalBytes = 0;
            for (Path p : candidates) {
                String rel = workTree.relativize(p).toString().replace('\\', '/');
                if (MaskingEngine.isExcluded(rel)) {
                    files.add(new FileEntry(rel, 0, "EXCLUDED"));
                    excluded++;
                    continue;
                }
                byte[] bytes = Files.readAllBytes(p);
                totalBytes += bytes.length;
                if (bytes.length > workspaceProperties.getMaxFileBytes()) {
                    files.add(new FileEntry(rel, bytes.length, "TOO_LARGE"));
                    continue;
                }
                String content = new String(bytes, StandardCharsets.UTF_8);
                if (MaskingEngine.needsMasking(content)) {
                    files.add(new FileEntry(rel, bytes.length, "MASKED"));
                    masked++;
                } else {
                    files.add(new FileEntry(rel, bytes.length, "OK"));
                }
            }
            if (totalBytes > snapshotProperties.getArchiveMaxBytes()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "工作区超过归档上限 " + (snapshotProperties.getArchiveMaxBytes() / 1024 / 1024) + "MB，请精简后再求助");
            }
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "上下文采集失败：" + e.getMessage());
        }
        return new CollectPreview(files, masked, excluded,
                recentErrors(ws.getId()), lastCommitOf(ws), "");
    }

    // ===================== 创建求助单 + 默认分享链接（FR-06-01/07，AC-05） =====================

    /** 求助单创建结果，仅暴露公共响应模型。 */
    public record HelpCreated(HelpRequestDTO helpRequest, ShareLinkDTO shareLink, String shareUrl) {
    }

    /** 数据库提交后执行的求助归档请求。 */
    record HelpArchiveEvent(Long helpRequestId, String archiveKey, byte[] archiveBytes,
                            byte[] captureBytes) {
    }

    /**
     * 创建求助单：打包掩码归档 → 求助单 → 自动签发默认分享链接（COURSE_STAFF / 168h）。
     *
     * @param maskedPaths 学生确认的 MASKED 文件（二次确认通过集）
     * @param excludedPaths 学生确认的 EXCLUDED 文件（确认排除集）
     */
    @Transactional
    public HelpCreated create(Long userId, Long workspaceId, String title, String description,
                              String contextJson, String viewport, String domDigest,
                              String pageCaptureDataUrl, List<String> maskedPaths,
                              List<String> excludedPaths) throws IOException {
        Workspace ws = workspaceService.getOwned(workspaceId, userId);
        Set<String> maskedSet = Set.copyOf(maskedPaths == null ? List.of() : maskedPaths);
        Set<String> excludedSet = Set.copyOf(excludedPaths == null ? List.of() : excludedPaths);

        HelpRequest hr = new HelpRequest();
        hr.setWorkspaceId(ws.getId());
        hr.setStudentId(userId);
        hr.setCourseId(ws.getCourseId());
        hr.setTitle(title);
        hr.setDescription(description);
        hr.setStatus(HelpRequestStatus.PENDING.getValue());
        hr.setContextJson(contextJson);
        hr.setViewport(viewport);
        hr.setDomDigest(domDigest);
        hr.setArchiveStatus("PENDING");
        hr.setCreatedAt(LocalDateTime.now());
        helpRequestMapper.insert(hr);

        List<String> fileTree = new ArrayList<>();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int maskedCount = 0;
        int excludedCount = 0;
        try (var zip = new java.util.zip.ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            Path workTree = workspaceService.workspaceRoot().resolve(ws.getNamespace());
            try (var walk = Files.walk(workTree)) {
                for (Path p : walk.filter(Files::isRegularFile).toList()) {
                    String rel = workTree.relativize(p).toString().replace('\\', '/');
                    if (isIgnoredPath(workTree, p) || MaskingEngine.isExcluded(rel)
                            || excludedSet.contains(rel)) {
                        excludedCount++;
                        continue;
                    }
                    byte[] bytes = Files.readAllBytes(p);
                    if (bytes.length > workspaceProperties.getMaxFileBytes()
                            || bytes.length > snapshotProperties.getArchiveMaxBytes()) {
                        continue;
                    }
                    String content = new String(bytes, StandardCharsets.UTF_8);
                    if (maskedSet.contains(rel) || MaskingEngine.needsMasking(content)) {
                        content = MaskingEngine.mask(content);
                        bytes = content.getBytes(StandardCharsets.UTF_8);
                        maskedCount++;
                    }
                    zip.putNextEntry(new java.util.zip.ZipEntry(rel));
                    zip.write(bytes);
                    zip.closeEntry();
                    fileTree.add(rel);
                }
            }
        }
        hr.setMaskedCount(maskedCount);
        hr.setExcludedCount(excludedCount);
        hr.setErrorTags(autoErrorTags(ws.getId()));
        helpRequestMapper.updateById(hr);

        byte[] captureBytes = null;
        if (pageCaptureDataUrl != null && !pageCaptureDataUrl.isBlank()) {
            String data = pageCaptureDataUrl;
            String base64 = data.contains(",") ? data.substring(data.indexOf(',') + 1) : data;
            byte[] png = java.util.Base64.getDecoder().decode(base64);
            if (png.length <= 2L * 1024 * 1024) {
                captureBytes = png;
            }
        }
        eventPublisher.publishEvent(new HelpArchiveEvent(hr.getId(),
                "help/" + hr.getId() + ".zip", buffer.toByteArray(), captureBytes));

        // 3) 自动签发默认分享链接（FR-06-07/08，AC-05：一次点击 5 秒内拿到链接）
        int expiryHours = Integer.parseInt(sysConfigService.get(
                io.github.kevin.codify.service.SysConfigService.SHARE_EXPIRY_HOURS,
                String.valueOf(defaultExpiryHours)));
        ShareLink link = createShareLink(hr, userId, ShareLink.SCOPE_COURSE_STAFF,
                null, expiryHours, false);

        // 4) 站内通知（FR-08-01 对接）
        notify(hr.getStudentId(), "HELP_CREATED", String.format(
                "{\"helpRequestId\":%d,\"title\":\"%s\"}", hr.getId(), title));

        String url = shareUrlTemplate.replace("{code}", link.getShortCode());
        return new HelpCreated(toDTO(hr), toLinkDTO(link), url);
    }

    @Transactional
    public ShareLinkDTO createShareLink(Long helpRequestId, Long creatorId, String scope,
                                        String password, int expiryHours, boolean allowDownload) {
        HelpRequest hr = helpRequestMapper.selectById(helpRequestId);
        if (hr == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        return toLinkDTO(createShareLink(hr, creatorId, scope, password, expiryHours, allowDownload));
    }

    @Transactional
    public void markArchiveDone(Long helpRequestId, String archiveKey, String captureKey) {
        HelpRequest hr = helpRequestMapper.selectById(helpRequestId);
        if (hr == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        hr.setArchiveKey(archiveKey);
        hr.setArchiveStatus("DONE");
        hr.setPageCaptureKey(captureKey);
        helpRequestMapper.updateById(hr);
    }

    @Transactional
    public void markArchiveFailed(Long helpRequestId) {
        HelpRequest hr = helpRequestMapper.selectById(helpRequestId);
        if (hr == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        hr.setArchiveStatus("FAILED");
        helpRequestMapper.updateById(hr);
    }

    private static HelpRequestDTO toDTO(HelpRequest hr) {
        return new HelpRequestDTO(hr.getId(), hr.getWorkspaceId(), hr.getStudentId(),
                hr.getCourseId(), hr.getSnapshotId(), hr.getTitle(), hr.getDescription(),
                hr.getErrorTags(), hr.getStatus(), hr.getAssigneeId(), hr.getArchiveKey(),
                hr.getArchiveStatus(), hr.getPageCaptureKey(), hr.getDomDigest(),
                hr.getViewport(), hr.getContextJson(), hr.getMaskedCount(),
                hr.getExcludedCount(), hr.getCreatedAt());
    }

    private static ShareLinkDTO toLinkDTO(ShareLink link) {
        return new ShareLinkDTO(link.getId(), link.getHelpRequestId(), link.getShortCode(),
                link.getScope(), link.getAllowDownload(), link.getExpiresAt(), link.getRevoked(),
                link.getViewCount(), link.getCreatedBy(), link.getCreatedAt());
    }

    /**
     * 签发分享链接（SRS：POST /help-requests/{id}/share-links）。
     * 8 位不可枚举短码；scope/password/expiresInHours/allowDownload（FR-06-08）。
     */
    @Transactional
    ShareLink createShareLink(HelpRequest hr, Long creatorId, String scope,
                                     String password, int expiryHours, boolean allowDownload) {
        boolean isOwner = hr.getStudentId().equals(creatorId);
        boolean isStaff = cn.dev33.satoken.stp.StpUtil.hasRole("super-admin");
        if (!isStaff && !isOwner) {
            try {
                courseService.assertCourseManageable(hr.getCourseId());
                isStaff = true; // 任课教师可为其签发（工单打开分享页用）
            } catch (BusinessException ignored) {
                // 非任课
            }
        }
        if (!isOwner && !isStaff) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权为该求助单签发链接");
        }
        ShareLink link = new ShareLink();
        link.setHelpRequestId(hr.getId());
        link.setShortCode(generateShortCode());
        link.setScope(scope == null ? ShareLink.SCOPE_COURSE_STAFF : scope);
        if (ShareLink.SCOPE_PASSWORD.equals(link.getScope())) {
            if (password == null || password.isBlank()) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "口令访问必须设置口令");
            }
            link.setPasswordHash(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                    .encode(password));
        }
        link.setAllowDownload(allowDownload ? 1 : 0);
        link.setExpiresAt(LocalDateTime.now().plusHours(Math.max(1, expiryHours)));
        link.setRevoked(0);
        link.setCreatedBy(creatorId);
        link.setCreatedAt(LocalDateTime.now());
        shareLinkMapper.insert(link);
        return link;
    }

    /** 撤销链接（FR-06-09）：撤销后所有已签发 URL 立即失效。 */
    @Transactional
    public void revoke(Long linkId, Long userId) {
        ShareLink link = shareLinkMapper.selectById(linkId);
        if (link == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "链接不存在");
        }
        HelpRequest hr = helpRequestMapper.selectById(link.getHelpRequestId());
        boolean isOwner = hr.getStudentId().equals(userId);
        boolean isStaff = cn.dev33.satoken.stp.StpUtil.hasRole("super-admin");
        if (!isOwner && !isStaff) {
            try {
                courseService.assertCourseManageable(hr.getCourseId());
                isStaff = true;
            } catch (BusinessException ignored) {
                // 非任课
            }
        }
        if (!isOwner && !isStaff) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权撤销该链接");
        }
        link.setRevoked(1);
        shareLinkMapper.updateById(link);
        // 审计（FR-09-02：创建或撤销链接为关键操作）
        SysOperationLog opLog = new SysOperationLog();
        opLog.setOperUser(String.valueOf(userId));
        opLog.setOperPath("/s/" + link.getShortCode());
        opLog.setOperType("SHARE_REVOKE");
        opLog.setOperTime(LocalDateTime.now());
        opLog.setOperParam("linkId=" + linkId);
        opLog.setResponseStatus(200);
        opLog.setDurationMs(0);
        opLog.setCreatedAt(LocalDateTime.now());
        operationLogMapper.insert(opLog);
        log.info("分享链接已撤销 code={} by {}", link.getShortCode(), userId);
    }

    // ===================== 错误归类（FR-07-03） =====================

    /** 按错误消息关键词自动归类错误类型标签。 */
    private String autoErrorTags(Long workspaceId) {
        List<ErrorItem> errors = recentErrors(workspaceId);
        Set<String> tags = new java.util.LinkedHashSet<>();
        for (ErrorItem e : errors) {
            String m = (e.message() == null ? "" : e.message()).toLowerCase();
            if (m.contains("syntaxerror") || m.contains("unexpected token")) {
                tags.add("语法错误");
            } else if (m.contains("404") || m.contains("failed to load resource")) {
                tags.add("资源404");
            } else if (m.contains("cors") || m.contains("cross-origin")) {
                tags.add("跨域");
            } else if (m.contains("cdn") || m.contains("net::err") || e.type().equals("request")) {
                tags.add("CDN加载失败");
            } else if (m.contains("cannot read properties of null") || m.contains("of undefined")) {
                tags.add("DOM未就绪");
            } else if (!m.isEmpty()) {
                tags.add("逻辑错误");
            }
        }
        return String.join(",", tags);
    }

    // ===================== 内部 =====================

    /** 最近 30 分钟浏览器错误，按级别与去重截断（SRS 11 章：上限 200）。 */
    List<ErrorItem> recentErrors(Long workspaceId) {
        List<BrowserError> rows = browserErrorMapper.selectRecent(
                workspaceId, LocalDateTime.now().minusMinutes(30), MAX_ERRORS);
        Map<String, ErrorItem> dedup = new LinkedHashMap<>();
        for (BrowserError e : rows) {
            dedup.putIfAbsent(e.getType() + "|" + e.getMessage(), new ErrorItem(
                    e.getType(), e.getMessage(), e.getFilePath(), e.getLineNo(),
                    e.getLevel(), e.getCapturedAt() == null ? null : e.getCapturedAt().toString()));
        }
        return List.copyOf(dedup.values());
    }

    private String lastCommitOf(Workspace ws) {
        Long submissionCount = submissionMapper.selectCount(
                new QueryWrapper<CodeSubmission>().eq("workspace_id", ws.getId()));
        CodeSubmission latest = submissionMapper.selectLatest(ws.getId(), 1);
        return latest != null ? latest.getGitCommit() : ("无提交（提交 " + submissionCount + "）");
    }

    private boolean isIgnoredPath(Path workTree, Path p) {
        String rel = workTree.relativize(p).toString().replace('\\', '/');
        return rel.startsWith(".git/") || rel.contains("/.git/") || rel.contains("/node_modules/")
                || rel.contains("/dist/") || rel.contains("/build/");
    }

    /** 生成 8 位不可枚举短码（SecureRandom，去易混淆字符，查重）。 */
    private String generateShortCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(SHORT_CODE_LEN);
            for (int i = 0; i < SHORT_CODE_LEN; i++) {
                sb.append(SHORT_CODE_ALPHABET.charAt(RANDOM.nextInt(SHORT_CODE_ALPHABET.length())));
            }
            String code = sb.toString();
            Long exists = shareLinkMapper.selectCount(
                    new QueryWrapper<ShareLink>().eq("short_code", code));
            if (exists == 0) {
                return code;
            }
        }
        throw new BusinessException(ApiCode.INTERNAL, "短码生成冲突，请重试");
    }

    private void notify(Long userId, String type, String payloadJson) {
        try {
            SysMessage message = new SysMessage();
            message.setUserId(userId);
            message.setType(type);
            message.setPayloadJson(payloadJson);
            message.setCreatedAt(LocalDateTime.now());
            messageMapper.insert(message);
        } catch (Exception e) {
            log.warn("站内消息写入失败 userId={} type={}: {}", userId, type, e.getMessage());
        }
    }
}
