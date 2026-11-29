package io.github.kevin.codify.workspace;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.entity.ShareComment;
import io.github.kevin.codify.entity.ShareLink;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareCommentMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.CourseDTO;
import io.github.kevin.codify.web.dto.resp.HelpCreatedDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestDTO;
import io.github.kevin.codify.web.dto.resp.HelpRequestListItemDTO;
import io.github.kevin.codify.web.dto.resp.PreviewFileDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkDTO;
import io.github.kevin.codify.web.dto.resp.ShareLinkListItemDTO;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HelpRequestFacadeServiceImpl implements HelpRequestFacadeService {

    private final HelpRequestService helpRequestService;
    private final ShareAccessService shareAccessService;
    private final HelpRequestMapper helpRequestMapper;
    private final ShareCommentMapper shareCommentMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final CourseService courseService;
    private final UserMapper userMapper;

    @Override
    public HelpRequestService.CollectPreview collect(Long workspaceId) {
        return helpRequestService.collect(StpUtil.getLoginIdAsLong(), workspaceId);
    }

    @Override
    public HelpCreatedDTO create(Long workspaceId, String title, String description, String contextJson,
                                 String viewport, String domDigest, String pageCaptureDataUrl,
                                 List<String> maskedPaths, List<String> excludedPaths) throws IOException {
        HelpRequestService.HelpCreated result = helpRequestService.create(
                StpUtil.getLoginIdAsLong(), workspaceId, title, description, contextJson,
                viewport, domDigest, pageCaptureDataUrl, maskedPaths, excludedPaths);
        return new HelpCreatedDTO(result.helpRequest(), result.shareLink(), result.shareUrl());
    }

    @Override
    @Transactional(readOnly = true)
    public List<HelpRequestListItemDTO> list(Long courseId, String status) {
        Long userId = StpUtil.getLoginIdAsLong();
        String scope;
        List<Long> taughtCourseIds = List.of();
        if (StpUtil.hasRole("super-admin")) {
            scope = "ALL";
        } else if (StpUtil.hasRole("teacher")) {
            scope = "COURSE";
            taughtCourseIds = courseService.listVisibleCourses().stream()
                    .filter(c -> c.getStatus() == 1).map(CourseDTO::getId).toList();
            if (taughtCourseIds.isEmpty()) {
                return List.of();
            }
        } else {
            scope = "STUDENT";
        }
        List<HelpRequest> rows = helpRequestMapper.listVisible(
                scope, taughtCourseIds, userId, courseId, status, 200);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> courseNames = courseService.listVisibleCourses().stream()
                .filter(c -> c.getId() != null && c.getName() != null)
                .collect(Collectors.toMap(CourseDTO::getId, CourseDTO::getName, (a, b) -> a));
        Set<Long> studentIds = rows.stream().map(HelpRequest::getStudentId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, User> users = studentIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(studentIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
        Map<Long, String> shareCodes = new HashMap<>();
        shareLinkMapper.selectList(new LambdaQueryWrapper<ShareLink>()
                        .in(ShareLink::getHelpRequestId, rows.stream().map(HelpRequest::getId).toList())
                        .eq(ShareLink::getRevoked, 0)
                        .gt(ShareLink::getExpiresAt, LocalDateTime.now())
                        .orderByDesc(ShareLink::getCreatedAt))
                .forEach(link -> shareCodes.putIfAbsent(link.getHelpRequestId(), link.getShortCode()));
        return rows.stream().map(row -> {
            User user = users.get(row.getStudentId());
            String studentName = user == null ? null
                    : (user.getNickname() != null && !user.getNickname().isBlank()
                            ? user.getNickname() : user.getUsername());
            return new HelpRequestListItemDTO(row.getId(), row.getWorkspaceId(), row.getCourseId(),
                    courseNames.get(row.getCourseId()), row.getStudentId(), studentName,
                    row.getTitle(), row.getDescription(), row.getErrorTags(), row.getStatus(),
                    row.getMaskedCount(), row.getExcludedCount(), row.getSnapshotId(),
                    row.getCreatedAt(), shareCodes.get(row.getId()));
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public HelpRequestDTO get(Long id) {
        HelpRequest helpRequest = requiredHelpRequest(id);
        assertCanView(helpRequest);
        return toDTO(helpRequest);
    }

    @Override
    public PreviewFileDTO readPreviewFile(Long id, String path) throws IOException {
        HelpRequest helpRequest = requiredHelpRequest(id);
        assertCanView(helpRequest);
        String normalized = WorkspacePathUtils.normalizeAndValidate(path);
        if (normalized.contains("/.") || normalized.startsWith(".")) {
            return null;
        }
        String resolvedPath = normalized.isEmpty() ? "index.html" : normalized;
        String content = shareAccessService.readArchiveFile(helpRequest.getArchiveKey(), resolvedPath);
        if (content == null && !normalized.isEmpty()) {
            resolvedPath = "index.html";
            content = shareAccessService.readArchiveFile(helpRequest.getArchiveKey(), resolvedPath);
        }
        return content == null ? null : new PreviewFileDTO(
                resolvedPath, content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override
    public HelpRequestDTO changeStatus(Long id, String status) {
        return toDTO(shareAccessService.changeStatus(id, status, StpUtil.getLoginIdAsLong()));
    }

    @Override
    public ShareCommentDTO addComment(Long id, String filePath, Integer lineNo,
                                      String content, Long parentId) {
        return shareAccessService.addComment(id, filePath, lineNo, content,
                parentId, StpUtil.getLoginIdAsLong());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShareCommentDTO> comments(Long id) {
        assertCanView(requiredHelpRequest(id));
        return shareCommentMapper.selectList(new LambdaQueryWrapper<ShareComment>()
                        .eq(ShareComment::getHelpRequestId, id)
                        .orderByAsc(ShareComment::getCreatedAt))
                .stream().map(HelpRequestFacadeServiceImpl::toCommentDTO).toList();
    }

    @Override
    @Transactional
    public ShareLinkListItemDTO shareUrl(Long id) {
        HelpRequest helpRequest = requiredHelpRequest(id);
        assertCanView(helpRequest);
        List<ShareLink> links = shareLinkMapper.selectList(new LambdaQueryWrapper<ShareLink>()
                .eq(ShareLink::getHelpRequestId, id)
                .eq(ShareLink::getRevoked, 0)
                .gt(ShareLink::getExpiresAt, LocalDateTime.now())
                .orderByDesc(ShareLink::getCreatedAt));
        if (links.isEmpty()) {
            ShareLinkDTO created = helpRequestService.createShareLink(id, StpUtil.getLoginIdAsLong(),
                    ShareLink.SCOPE_COURSE_STAFF, null, 168, false);
            return toLinkListItem(created);
        }
        return toLinkListItem(links.get(0));
    }

    @Override
    public ShareLinkListItemDTO createShareLink(Long id, String scope, String password,
                                                Integer expiresInHours, Boolean allowDownload) {
        HelpRequest helpRequest = requiredHelpRequest(id);
        assertCanView(helpRequest);
        ShareLinkDTO created = helpRequestService.createShareLink(id, StpUtil.getLoginIdAsLong(),
                scope, password, expiresInHours == null ? 168 : expiresInHours,
                Boolean.TRUE.equals(allowDownload));
        return toLinkListItem(created);
    }

    @Override
    public void revokeShareLink(Long linkId) {
        helpRequestService.revoke(linkId, StpUtil.getLoginIdAsLong());
    }

    private HelpRequest requiredHelpRequest(Long id) {
        HelpRequest helpRequest = helpRequestMapper.selectById(id);
        if (helpRequest == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "求助单不存在");
        }
        return helpRequest;
    }

    private void assertCanView(HelpRequest helpRequest) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        if (userId.equals(helpRequest.getStudentId()) || StpUtil.hasRole("super-admin")) {
            return;
        }
        try {
            courseService.assertCourseManageable(helpRequest.getCourseId());
        } catch (BusinessException e) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问该求助单");
        }
    }

    static HelpRequestDTO toDTO(HelpRequest request) {
        return new HelpRequestDTO(request.getId(), request.getWorkspaceId(), request.getStudentId(),
                request.getCourseId(), request.getSnapshotId(), request.getTitle(), request.getDescription(),
                request.getErrorTags(), request.getStatus(), request.getAssigneeId(), request.getArchiveKey(),
                request.getArchiveStatus(), request.getPageCaptureKey(), request.getDomDigest(),
                request.getViewport(), request.getContextJson(), request.getMaskedCount(),
                request.getExcludedCount(), request.getCreatedAt());
    }

    static ShareLinkDTO toLinkDTO(ShareLink link) {
        return new ShareLinkDTO(link.getId(), link.getHelpRequestId(), link.getShortCode(), link.getScope(),
                link.getAllowDownload(), link.getExpiresAt(), link.getRevoked(), link.getViewCount(),
                link.getCreatedBy(), link.getCreatedAt());
    }

    static ShareLinkListItemDTO toLinkListItem(ShareLink link) {
        return new ShareLinkListItemDTO(link.getId(), link.getShortCode(),
                link.getExpiresAt().toString(), link.getScope());
    }

    static ShareLinkListItemDTO toLinkListItem(ShareLinkDTO link) {
        return new ShareLinkListItemDTO(link.id(), link.shortCode(),
                link.expiresAt().toString(), link.scope());
    }

    static ShareCommentDTO toCommentDTO(ShareComment comment) {
        return new ShareCommentDTO(comment.getId(), comment.getHelpRequestId(), comment.getFilePath(),
                comment.getLineNo(), comment.getContent(), comment.getAuthorId(), comment.getParentId(),
                comment.getCreatedAt());
    }
}
