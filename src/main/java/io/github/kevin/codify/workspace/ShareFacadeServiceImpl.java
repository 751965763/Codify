package io.github.kevin.codify.workspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ShareComment;
import io.github.kevin.codify.web.dto.resp.ShareAccessDTO;
import io.github.kevin.codify.web.dto.resp.ShareArchiveDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareFileContentDTO;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShareFacadeServiceImpl implements ShareFacadeService {

    private static final long TOKEN_TTL_SECONDS = 3600;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final ShareAccessService shareAccessService;
    private final Environment environment;

    @Value("${codify.preview.help-url-template:http://localhost:8080/api/v1/preview/help/{helpId}/{token}/}")
    private String helpUrlTemplate;

    @Override
    public ShareAccessDTO access(String shortCode, String password) throws IOException {
        ShareAccessService.ShareContext context = shareAccessService.access(shortCode, password);
        var helpRequest = context.helpRequest();
        long expiresAt = System.currentTimeMillis() / 1000 + TOKEN_TTL_SECONDS;
        String payload = "help:" + helpRequest.id() + ":" + expiresAt;
        String token = helpRequest.id() + "." + expiresAt + "." + hmac(payload);
        String reproduceUrl = helpUrlTemplate.replace("{helpId}", String.valueOf(helpRequest.id()))
                .replace("{token}", token);
        return new ShareAccessDTO(helpRequest.id(), helpRequest.title(), helpRequest.description(),
                helpRequest.status(), helpRequest.errorTags(), helpRequest.maskedCount(),
                helpRequest.excludedCount(), helpRequest.contextJson(), helpRequest.viewport(),
                helpRequest.pageCaptureKey(), context.files(), context.viewerName(),
                context.viewerIsTeacher(), context.downloadUrl(), reproduceUrl,
                parseFrozenErrors(helpRequest.contextJson()));
    }

    @Override
    public ShareFileContentDTO file(String shortCode, String path) throws IOException {
        ShareAccessService.ShareContext context = shareAccessService.access(shortCode, null);
        String content = shareAccessService.readArchiveFile(context.helpRequest().archiveKey(), path);
        if (content == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "归档中不存在文件：" + path);
        }
        return new ShareFileContentDTO(path, content);
    }

    @Override
    public ShareArchiveDTO archive(String shortCode) throws IOException {
        ShareAccessService.ShareContext context = shareAccessService.access(shortCode, null);
        if (context.downloadUrl() == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "该链接未开放下载");
        }
        return new ShareArchiveDTO(shareAccessService.archiveBytes(context.helpRequest().archiveKey()),
                "help-" + context.helpRequest().id() + ".zip");
    }

    @Override
    public List<ShareCommentDTO> comments(String shortCode) throws IOException {
        ShareAccessService.ShareContext context = shareAccessService.access(shortCode, null);
        return shareAccessService.comments(context.helpRequest().id()).stream()
                .map(ShareFacadeServiceImpl::toDTO).toList();
    }

    private List<HelpRequestService.ErrorItem> parseFrozenErrors(String contextJson) {
        List<HelpRequestService.ErrorItem> errors = new ArrayList<>();
        if (contextJson == null || !contextJson.contains("\"errors\"")) {
            return errors;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(contextJson);
            if (root.has("errors") && root.get("errors").isArray()) {
                for (JsonNode node : root.get("errors")) {
                    errors.add(new HelpRequestService.ErrorItem(
                            node.path("type").asText("error"), node.path("message").asText(""),
                            node.hasNonNull("filePath") ? node.get("filePath").asText() : null,
                            node.hasNonNull("lineNo") ? node.get("lineNo").asInt() : null,
                            node.path("level").asText("error"),
                            node.hasNonNull("capturedAt") ? node.get("capturedAt").asText() : null));
                }
            }
        } catch (Exception e) {
            log.warn("冻结报错解析失败：{}", e.getMessage());
        }
        return errors;
    }

    private static ShareCommentDTO toDTO(ShareComment comment) {
        return new ShareCommentDTO(comment.getId(), comment.getHelpRequestId(), comment.getFilePath(),
                comment.getLineNo(), comment.getContent(), comment.getAuthorId(), comment.getParentId(),
                comment.getCreatedAt());
    }

    private String hmac(String payload) {
        String secret = environment.getProperty("sa-token.jwt-secret");
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("缺少预览签名密钥 sa-token.jwt-secret");
        }
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC 不可用", e);
        }
    }
}
