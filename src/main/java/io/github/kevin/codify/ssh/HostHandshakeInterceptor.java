package io.github.kevin.codify.ssh;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.service.ExamAccessService;
import io.github.kevin.codify.service.ExamSessionService;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * SSH WebSocket 握手拦截器（鉴权 + 主机存在性校验 + 考试主机管控）。
 *
 * <p>WebSocket 不走 Spring MVC 拦截器链，故在此处基于 Sa-Token 的<b>非 Servlet</b> API 完成鉴权：
 * <ol>
 *   <li>从握手 query {@code ?token=&lt;jwt&gt;}（或 {@code Authorization} 头）取出 JWT；</li>
 *   <li>用 {@link StpUtil#getLoginIdByToken(String)} 校验登录态（无效/过期返回 null 或抛异常→拒绝）；</li>
 *   <li>用 {@link StpUtil#hasPermission(Object, String)} 校验 {@code ssh:connect} 权限；</li>
 *   <li>从路径 {@code /ws/ssh/{hostId}} 解析 hostId 并校验主机存在；</li>
 *   <li>V11 新增：调用 {@link ExamAccessService#isHostAllowedForUser(Long, Long)} 做
 *       考试期间主机范围管控（有进行中考试会话时 hostId 必须在 exam_host 集合内，
 *       fail-close；无进行中考试则练习照旧放行）；</li>
 *   <li>全部通过后将 {@code userId} 与 {@code hostId} 放入 session attributes 供后续使用。</li>
 * </ol>
 */
@Slf4j
@Component
public class HostHandshakeInterceptor implements HandshakeInterceptor {

    private static final Pattern HOST_ID_PATTERN = Pattern.compile("/ws/ssh/(\\d+)");
    private static final String ADHOC_PATH = "/ws/ssh/adhoc";
    private static final String SSH_CONNECT_PERMISSION = "ssh:connect";

    private final HostMapper hostMapper;
    private final ExamAccessService examAccessService;
    private final ExamSessionService examSessionService;

    public HostHandshakeInterceptor(HostMapper hostMapper, ExamAccessService examAccessService) {
        this(hostMapper, examAccessService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public HostHandshakeInterceptor(HostMapper hostMapper, ExamAccessService examAccessService,
                                    ExamSessionService examSessionService) {
        this.hostMapper = hostMapper;
        this.examAccessService = examAccessService;
        this.examSessionService = examSessionService;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        // 1. token 校验（非 Servlet 上下文）
        String token = extractToken(request);
        if (token == null || token.isBlank()) {
            return false;
        }
        Object loginId;
        try {
            loginId = StpUtil.getLoginIdByToken(token);
        } catch (Exception e) {
            return false;
        }
        if (loginId == null) {
            return false;
        }

        // 2. 权限校验（ssh:connect）
        boolean hasPermission;
        try {
            hasPermission = StpUtil.hasPermission(loginId, SSH_CONNECT_PERMISSION);
        } catch (Exception e) {
            return false;
        }
        if (!hasPermission) {
            return false;
        }

        Long userId = parseUserId(loginId);
        if (userId == null) {
            return false;
        }

        // 3. 路径分支：ad-hoc（仅 token + ssh:connect） vs 主机模式（额外校验主机存在）
        String path = request.getURI().getPath();
        if (ADHOC_PATH.equals(path)) {
            try {
                if (examAccessService.hasActiveExam(userId)) {
                    return false;
                }
            } catch (Exception e) {
                log.warn("ad-hoc 考试管控校验异常，fail-close 拒绝握手：userId={}, err={}",
                        userId, e.getMessage());
                return false;
            }
            attributes.put("userId", userId);
            attributes.put("mode", "adhoc");
            return true;
        }

        Matcher matcher = HOST_ID_PATTERN.matcher(path);
        if (!matcher.find()) {
            return false;
        }
        Long hostId = Long.parseLong(matcher.group(1));
        Host host = hostMapper.selectById(hostId);
        if (host == null || !host.isEnabled()) {
            return false;
        }
        boolean privileged;
        try {
            privileged = StpUtil.hasRole(loginId, "super-admin");
        } catch (Exception e) {
            return false;
        }
        if (!privileged && !userId.equals(host.getUserId())
                && !examAccessService.isHostSharedForUser(userId, hostId)) {
            return false;
        }

        // 4. V11 考试主机管控（fail-close）：有进行中考试会话时，hostId 必须在
        //    exam_host 集合内；exam_host 为空 = 学生自选主机 + 留痕；无进行中考试则放行。
        //    服务内部异常时已 fail-close 返回 false；此处兜底 catch，保证管控异常不中断握手链。
        boolean examAllowed;
        try {
            examAllowed = examAccessService.isHostAllowedForUser(userId, hostId);
        } catch (Exception e) {
            log.warn("考试主机管控校验异常，fail-close 拒绝握手：userId={}, hostId={}, err={}",
                    userId, hostId, e.getMessage());
            return false;
        }
        if (!examAllowed) {
            log.warn("SSH 握手被考试主机管控拒绝：userId={}, hostId={}", userId, hostId);
            return false;
        }

        Long examSessionId = queryLong(request, "examSessionId");
        Long answerId = queryLong(request, "answerId");
        if (examSessionId != null || answerId != null) {
            if (examSessionService == null || examSessionId == null || answerId == null) {
                return false;
            }
            try {
                examSessionService.validateTerminalAccess(examSessionId, answerId, hostId, userId);
            } catch (Exception e) {
                log.warn("考试终端绑定校验失败：userId={}, hostId={}, sessionId={}, answerId={}, err={}",
                        userId, hostId, examSessionId, answerId, e.getMessage());
                return false;
            }
            attributes.put("examSessionId", examSessionId);
            attributes.put("examAnswerId", answerId);
        }

        attributes.put("userId", userId);
        attributes.put("hostId", hostId);
        attributes.put("mode", "host");
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception) {
        // 无需处理
    }

    private String extractToken(ServerHttpRequest request) {
        String query = request.getURI().getQuery();
        if (query != null) {
            for (String pair : query.split("&")) {
                int idx = pair.indexOf('=');
                if (idx > 0) {
                    String key = pair.substring(0, idx);
                    String value = pair.substring(idx + 1);
                    if ("token".equals(key) && !value.isBlank()) {
                        return stripBearer(value);
                    }
                }
            }
        }
        String auth = request.getHeaders().getFirst("Authorization");
        if (auth != null && !auth.isBlank()) {
            return stripBearer(auth);
        }
        return null;
    }

    private String stripBearer(String token) {
        if (token.startsWith("Bearer ")) {
            return token.substring(7);
        }
        if (token.startsWith("Bearer")) {
            return token.substring(6);
        }
        return token;
    }

    private Long queryLong(ServerHttpRequest request, String name) {
        String query = request.getURI().getQuery();
        if (query != null) {
            for (String pair : query.split("&")) {
                int idx = pair.indexOf('=');
                if (idx > 0 && name.equals(pair.substring(0, idx))) {
                    try {
                        return Long.valueOf(pair.substring(idx + 1));
                    } catch (NumberFormatException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private Long parseUserId(Object loginId) {
        if (loginId instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(loginId.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
