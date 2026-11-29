package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.enums.HelpRequestStatus;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.entity.ShareComment;
import io.github.kevin.codify.entity.ShareLink;
import io.github.kevin.codify.entity.SysMessage;
import io.github.kevin.codify.entity.SysOperationLog;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareCommentMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.SysMessageMapper;
import io.github.kevin.codify.mapper.SysOperationLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkDTO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 分享访问服务（FR-06-08/09/10/16）。
 *
 * <p>访问校验四道闸：短码存在 → 未撤销 → 未过期 → 访问范围
 * （SELF 仅本人 / COURSE_STAFF 本课程教师助教 / PASSWORD 凭口令）。
 * 每次访问写审计日志并累加 view_count（FR-06-16 / FR-09-02）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShareAccessService {

    private final ShareLinkMapper shareLinkMapper;
    private final HelpRequestMapper helpRequestMapper;
    private final ShareCommentMapper commentMapper;
    private final UserMapper userMapper;
    private final SysOperationLogMapper operationLogMapper;
    private final SysMessageMapper messageMapper;
    private final CourseService courseService;
    private final SnapshotArchiveService archiveService;
    private final TransactionTemplate transactionTemplate;

    // ===================== 访问校验（FR-06-08） =====================

    /**
     * 校验分享链接访问权限（不校验通过不改计数）。
     *
     * @return ShareLink（已校验有效）
     */
    @Transactional(readOnly = true)
    ShareLink validate(String shortCode, String password) {
        ShareLink link = shareLinkMapper.selectOne(
                new QueryWrapper<ShareLink>().eq("short_code", shortCode));
        if (link == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "分享链接不存在");
        }
        if (link.getRevoked() != 0) {
            // FR-06-09：撤销后所有已签发 URL 立即失效
            throw new BusinessException(ApiCode.FORBIDDEN, "链接已被撤销，立即失效");
        }
        if (link.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "链接已过期（" + link.getExpiresAt() + "）");
        }
        HelpRequest hr = helpRequestMapper.selectById(link.getHelpRequestId());
        Long userId = StpUtil.getLoginIdAsLong();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        switch (link.getScope()) {
            case ShareLink.SCOPE_SELF -> {
                if (!hr.getStudentId().equals(userId) && !StpUtil.hasRole("super-admin")) {
                    throw new BusinessException(ApiCode.FORBIDDEN, "该链接仅提问者本人可见");
                }
            }
            case ShareLink.SCOPE_COURSE_STAFF -> {
                if (!hr.getStudentId().equals(userId) && !StpUtil.hasRole("super-admin")) {
                    try {
                        courseService.assertCourseManageable(hr.getCourseId());
                    } catch (BusinessException e) {
                        throw new BusinessException(ApiCode.FORBIDDEN, "该链接仅本课程教师与助教可见");
                    }
                }
            }
            case ShareLink.SCOPE_PASSWORD -> {
                boolean isStaff = hr.getStudentId().equals(userId) || StpUtil.hasRole("super-admin");
                if (!isStaff) {
                    try {
                        courseService.assertCourseManageable(hr.getCourseId());
                        isStaff = true;
                    } catch (BusinessException ignored) {
                        // 非任教教师 → 走口令校验
                    }
                }
                if (!isStaff) {
                    if (password == null || link.getPasswordHash() == null
                            || !new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                                    .matches(password, link.getPasswordHash())) {
                        throw new BusinessException(ApiCode.FORBIDDEN, "口令错误");
                    }
                }
            }
            default -> throw new BusinessException(ApiCode.FORBIDDEN, "未知的访问范围");
        }
        return link;
    }

    // ===================== 上下文读取（FR-06-10） =====================

    /** 文件条目（来自掩码归档）。 */
    public record ShareFile(String path, long size, boolean masked) {
    }

    /** 只读上下文（分享页一次性装载）。 */
    record ShareContext(HelpRequestDTO helpRequest, ShareLinkDTO link, List<ShareFile> files,
                        String viewerName, boolean viewerIsTeacher,
                        String downloadUrl, String reproduceUrl) {
    }

    record AccessState(HelpRequestDTO helpRequest, ShareLinkDTO link, String viewerName,
                       boolean viewerIsTeacher, String downloadUrl) {
    }

    record CommentTarget(HelpRequestDTO helpRequest, Long authorId) {
    }

    /**
     * 校验并返回只读上下文（审计 + 计数，FR-06-16）。
     */
    public ShareContext access(String shortCode, String password) throws IOException {
        AccessState state = transactionTemplate.execute(status -> recordAccess(shortCode, password));
        List<ShareFile> files;
        try {
            files = listArchiveFiles(state.helpRequest().archiveKey());
        } catch (IOException e) {
            throw new BusinessException(ApiCode.INTERNAL, "归档读取失败：" + e.getMessage());
        }
        return new ShareContext(state.helpRequest(), state.link(), files,
                state.viewerName(), state.viewerIsTeacher(), state.downloadUrl(), null);
    }

    AccessState recordAccess(String shortCode, String password) {
        ShareLink link = validate(shortCode, password);
        HelpRequest hr = helpRequestMapper.selectById(link.getHelpRequestId());
        Long userId = StpUtil.getLoginIdAsLong();
        User viewer = userMapper.selectById(userId);

        SysOperationLog opLog = new SysOperationLog();
        opLog.setOperUser(viewer != null ? viewer.getUsername() : String.valueOf(userId));
        opLog.setOperPath("/s/" + shortCode);
        opLog.setOperType("SHARE_VIEW");
        opLog.setOperTime(LocalDateTime.now());
        opLog.setOperParam("helpRequestId=" + hr.getId());
        opLog.setResponseStatus(200);
        opLog.setDurationMs(0);
        opLog.setCreatedAt(LocalDateTime.now());
        operationLogMapper.insert(opLog);
        link.setViewCount(link.getViewCount() + 1);
        shareLinkMapper.updateById(link);

        boolean isTeacher = !hr.getStudentId().equals(userId)
                && (StpUtil.hasRole("teacher") || StpUtil.hasRole("super-admin"));
        if (isTeacher && hr.getAssigneeId() == null) {
            hr.setAssigneeId(userId);
            helpRequestMapper.updateById(hr);
        }

        String downloadUrl = link.getAllowDownload() == 1
                ? "/api/v1/share/" + shortCode + "/archive" : null;
        return new AccessState(toDTO(hr), toDTO(link),
                viewer != null ? (viewer.getNickname() + " " + viewer.getUsername())
                        : String.valueOf(userId),
                isTeacher, downloadUrl);
    }

    /** 读取掩码归档中的文件内容（diff/代码查看，AC-05）。 */
    public String readArchiveFile(String archiveKey, String path) throws IOException {
        String normalized = WorkspacePathUtils.normalizeAndValidate(path);
        byte[] zip = archiveService.download(archiveKey).readAllBytes();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.getName().equals(normalized)) {
                    return new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        return null;
    }

    /** 掩码归档文件清单（分享页文件树）。 */
    List<ShareFile> listArchiveFiles(String archiveKey) throws IOException {
        Map<String, ShareFile> files = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(
                new ByteArrayInputStream(archiveService.download(archiveKey).readAllBytes()),
                StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                boolean masked = MaskingEngine.needsMasking(
                        new String(zis.readAllBytes(), StandardCharsets.UTF_8));
                files.putIfAbsent(entry.getName(),
                        new ShareFile(entry.getName(), entry.getSize(), masked));
            }
        }
        return List.copyOf(files.values());
    }

    /** 掩码归档整体导出（allowDownload=1 时，FR-06-08）。 */
    public byte[] archiveBytes(String archiveKey) throws IOException {
        return archiveService.download(archiveKey).readAllBytes();
    }

    // ===================== 行内批注与状态流转（FR-06-13/15） =====================

    /** 新增行内批注或回复（文件+行锚点），批注通知提问学生（FR-06-13）。 */
    public ShareCommentDTO addComment(Long helpRequestId, String filePath, Integer lineNo,
                                      String content, Long parentId, Long authorId) {
        CommentTarget target = transactionTemplate.execute(
                status -> prepareComment(helpRequestId, authorId));
        if (filePath != null) {
            boolean found;
            try {
                found = listArchiveFiles(target.helpRequest().archiveKey()).stream()
                        .anyMatch(f -> f.path().equals(filePath));
            } catch (IOException e) {
                throw new BusinessException(ApiCode.INTERNAL, "归档读取失败：" + e.getMessage());
            }
            if (!found) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "批注锚点文件不存在：" + filePath);
            }
        }
        ShareComment inserted = transactionTemplate.execute(status ->
                insertComment(target, filePath, lineNo, content, parentId));
        return toDTO(inserted);
    }

    CommentTarget prepareComment(Long helpRequestId, Long authorId) {
        HelpRequest hr = helpRequestMapper.selectById(helpRequestId);
        if (hr == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        if (!hr.getStudentId().equals(authorId) && !StpUtil.hasRole("super-admin")) {
            courseService.assertCourseManageable(hr.getCourseId());
        }
        return new CommentTarget(toDTO(hr), authorId);
    }

    ShareComment insertComment(CommentTarget target, String filePath, Integer lineNo,
                               String content, Long parentId) {
        HelpRequest hr = helpRequestMapper.selectById(target.helpRequest().id());
        if (hr == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        if (!hr.getStudentId().equals(target.authorId()) && !StpUtil.hasRole("super-admin")) {
            courseService.assertCourseManageable(hr.getCourseId());
        }
        ShareComment comment = new ShareComment();
        comment.setHelpRequestId(hr.getId());
        comment.setFilePath(WorkspacePathUtils.normalizeAndValidate(filePath == null ? "" : filePath)
                .isEmpty() ? null : filePath);
        comment.setLineNo(lineNo);
        comment.setContent(content);
        comment.setAuthorId(target.authorId());
        comment.setParentId(parentId);
        comment.setCreatedAt(LocalDateTime.now());
        commentMapper.insert(comment);

        if (!target.authorId().equals(hr.getStudentId())) {
            notify(hr.getStudentId(), "HELP_COMMENT", String.format(
                    "{\"helpRequestId\":%d,\"file\":\"%s\",\"line\":%s}",
                    hr.getId(), filePath == null ? "" : filePath, lineNo == null ? "null" : lineNo));
        }
        return comment;
    }

    /** 求助单状态流转（FR-06-15：待处理→已定位→已解决→已关闭），变更通知学生。 */
    @Transactional
    HelpRequest changeStatus(Long helpRequestId, String status, Long operatorId) {
        HelpRequest hr = helpRequestMapper.selectById(helpRequestId);
        if (hr == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        boolean allowed = Arrays.stream(HelpRequestStatus.values())
                .anyMatch(candidate -> candidate.getValue().equals(status));
        if (!allowed) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "未知状态：" + status);
        }
        if (!hr.getStudentId().equals(operatorId) && !StpUtil.hasRole("super-admin")) {
            courseService.assertCourseManageable(hr.getCourseId());
        }
        hr.setStatus(status);
        if (!hr.getStudentId().equals(operatorId) && hr.getAssigneeId() == null) {
            hr.setAssigneeId(operatorId);
        }
        helpRequestMapper.updateById(hr);
        if (!operatorId.equals(hr.getStudentId())) {
            notify(hr.getStudentId(), "HELP_STATUS", String.format(
                    "{\"helpRequestId\":%d,\"status\":\"%s\",\"title\":\"%s\"}",
                    helpRequestId, status, hr.getTitle()));
        }
        return hr;
    }

    /** 求助单批注线程（FR-06-13）。 */
    @Transactional(readOnly = true)
    List<ShareComment> comments(Long helpRequestId) {
        return commentMapper.selectList(new QueryWrapper<ShareComment>()
                .eq("help_request_id", helpRequestId)
                .orderByAsc("created_at"));
    }

    /** 求助单文件 diff（相对上一次提交，FR-06-02，采集时冻结在 context_json.diff）。 */
    String readDiff(HelpRequest hr) throws IOException {
        String context = hr.getContextJson();
        if (context == null || !context.contains("\"diff\"")) {
            return "";
        }
        // 粗解析：直接取 diff 字段字符串（由采集端写入，避免引入 JSON 依赖）
        int idx = context.indexOf("\"diff\"");
        int start = context.indexOf('"', idx + 7) + 1;
        int end = start;
        while (end < context.length()) {
            char c = context.charAt(end);
            if (c == '\\') {
                end += 2;
                continue;
            }
            if (c == '"') {
                break;
            }
            end++;
        }
        return context.substring(start, Math.min(end, context.length()))
                .replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"");
    }

    private static HelpRequestDTO toDTO(HelpRequest hr) {
        return new HelpRequestDTO(hr.getId(), hr.getWorkspaceId(), hr.getStudentId(),
                hr.getCourseId(), hr.getSnapshotId(), hr.getTitle(), hr.getDescription(),
                hr.getErrorTags(), hr.getStatus(), hr.getAssigneeId(), hr.getArchiveKey(),
                hr.getArchiveStatus(), hr.getPageCaptureKey(), hr.getDomDigest(),
                hr.getViewport(), hr.getContextJson(), hr.getMaskedCount(),
                hr.getExcludedCount(), hr.getCreatedAt());
    }

    private static ShareLinkDTO toDTO(ShareLink link) {
        return new ShareLinkDTO(link.getId(), link.getHelpRequestId(), link.getShortCode(),
                link.getScope(), link.getAllowDownload(), link.getExpiresAt(), link.getRevoked(),
                link.getViewCount(), link.getCreatedBy(), link.getCreatedAt());
    }

    private static ShareCommentDTO toDTO(ShareComment comment) {
        return new ShareCommentDTO(comment.getId(), comment.getHelpRequestId(), comment.getFilePath(),
                comment.getLineNo(), comment.getContent(), comment.getAuthorId(), comment.getParentId(),
                comment.getCreatedAt());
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
