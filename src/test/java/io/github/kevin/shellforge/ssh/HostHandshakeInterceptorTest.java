package io.github.kevin.shellforge.ssh;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.service.ExamAccessService;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * WebSocket 握手鉴权单元测试（领域 3：WS 协议，重点）。
 *
 * <p>以 Mockito 桩接 {@link ServerHttpRequest}/{@link ServerHttpResponse}/{@link WebSocketHandler}
 * 与 {@code attributes} Map，并对 Sa-Token 静态门面 {@link StpUtil} 使用 {@code mockStatic} 桩接，
 * 不依赖真实数据库或 Sa-Token 运行时。主机存在性由 mock 的 {@link HostMapper} 判定；
 * V11 考试主机管控由 mock 的 {@link ExamAccessService} 判定（其内部规则另见
 * ExamAccessServiceImplTest）。
 *
 * <p>覆盖 7 个场景：①无 token→拒绝；②非法/无效 token→拒绝；③合法 token 但无 ssh:connect 权限→拒绝；
 * ④合法 token + 有 ssh:connect 权限 + 主机存在 + 考试管控放行→通过并注入 userId/hostId；
 * ⑤主机不存在→拒绝；⑥考试管控拒绝（fail-close）→拒绝；⑦考试管控异常→拒绝。
 */
@DisplayName("HostHandshakeInterceptor WebSocket 握手鉴权")
class HostHandshakeInterceptorTest {

    private final HostMapper hostMapper = mock(HostMapper.class);
    private final ExamAccessService examAccessService = mock(ExamAccessService.class);
    private final HostHandshakeInterceptor interceptor =
            new HostHandshakeInterceptor(hostMapper, examAccessService);

    @BeforeEach
    void setUp() {
        // 默认放行考试管控（无进行中考试），个别用例再覆盖
        lenient().when(examAccessService.isHostAllowedForUser(anyLong(), anyLong()))
                .thenReturn(true);
    }

    private ServerHttpRequest requestWith(String path, String query, String auth) {
        ServerHttpRequest req = mock(ServerHttpRequest.class);
        String uri = "ws://localhost" + path + (query != null ? "?" + query : "");
        when(req.getURI()).thenReturn(URI.create(uri));
        HttpHeaders headers = new HttpHeaders();
        if (auth != null) {
            headers.set("Authorization", auth);
        }
        when(req.getHeaders()).thenReturn(headers);
        return req;
    }

    private boolean handshake(String path, String query, String auth, Map<String, Object> attrs) {
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        WebSocketHandler wsHandler = mock(WebSocketHandler.class);
        return interceptor.beforeHandshake(requestWith(path, query, auth), response, wsHandler, attrs);
    }

    @Test
    @DisplayName("无 token（无 ?token= 也无 Authorization）→ 拒绝握手")
    void noToken_rejected() {
        Map<String, Object> attrs = new HashMap<>();
        try (var stp = mockStatic(StpUtil.class)) {
            boolean ok = handshake("/ws/ssh/7", null, null, attrs);
            assertThat(ok).isFalse();
            assertThat(attrs).doesNotContainKey("userId");
            assertThat(attrs).doesNotContainKey("hostId");
        }
    }

    @Test
    @DisplayName("非法/无效 token → 拒绝握手")
    void invalidToken_rejected() {
        Map<String, Object> attrs = new HashMap<>();
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("bad")).thenReturn(null);
            boolean ok = handshake("/ws/ssh/7", "token=bad", null, attrs);
            assertThat(ok).isFalse();
        }
    }

    @Test
    @DisplayName("合法 token 但无 ssh:connect 权限 → 拒绝握手")
    void noPermission_rejected() {
        Map<String, Object> attrs = new HashMap<>();
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("good")).thenReturn(7L);
            stp.when(() -> StpUtil.hasPermission(eq(7L), eq("ssh:connect"))).thenReturn(false);
            boolean ok = handshake("/ws/ssh/7", "token=good", null, attrs);
            assertThat(ok).isFalse();
        }
    }

    @Test
    @DisplayName("合法 token + 有 ssh:connect 权限 + 主机存在 → 通过并注入 userId/hostId")
    void valid_tokenAndPermissionAndHostExists_accepted() {
        Map<String, Object> attrs = new HashMap<>();
        Host host = new Host();
        host.setId(7L);
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("good")).thenReturn(7L);
            stp.when(() -> StpUtil.hasPermission(eq(7L), eq("ssh:connect"))).thenReturn(true);
            when(hostMapper.selectById(7L)).thenReturn(host);

            boolean ok = handshake("/ws/ssh/7", "token=good", null, attrs);
            assertThat(ok).isTrue();
            assertThat(attrs.get("userId")).isEqualTo(7L);
            assertThat(attrs.get("hostId")).isEqualTo(7L);
        }
    }

    @Test
    @DisplayName("主机不存在 → 拒绝握手")
    void hostNotExists_rejected() {
        Map<String, Object> attrs = new HashMap<>();
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("good")).thenReturn(7L);
            stp.when(() -> StpUtil.hasPermission(eq(7L), eq("ssh:connect"))).thenReturn(true);
            when(hostMapper.selectById(7L)).thenReturn(null);

            boolean ok = handshake("/ws/ssh/7", "token=good", null, attrs);
            assertThat(ok).isFalse();
        }
    }

    @Test
    @DisplayName("V11 考试主机管控拒绝（hostId 不在 exam_host 集合内）→ 拒绝握手")
    void examControlBlocked_rejected() {
        Map<String, Object> attrs = new HashMap<>();
        Host host = new Host();
        host.setId(7L);
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("good")).thenReturn(7L);
            stp.when(() -> StpUtil.hasPermission(eq(7L), eq("ssh:connect"))).thenReturn(true);
            when(hostMapper.selectById(7L)).thenReturn(host);
            when(examAccessService.isHostAllowedForUser(7L, 7L)).thenReturn(false);

            boolean ok = handshake("/ws/ssh/7", "token=good", null, attrs);
            assertThat(ok).isFalse();
            assertThat(attrs).doesNotContainKey("userId");
        }
    }

    @Test
    @DisplayName("V11 考试主机管控异常（fail-close）→ 拒绝握手")
    void examControlThrows_rejected() {
        Map<String, Object> attrs = new HashMap<>();
        Host host = new Host();
        host.setId(7L);
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("good")).thenReturn(7L);
            stp.when(() -> StpUtil.hasPermission(eq(7L), eq("ssh:connect"))).thenReturn(true);
            when(hostMapper.selectById(7L)).thenReturn(host);
            when(examAccessService.isHostAllowedForUser(7L, 7L))
                    .thenThrow(new RuntimeException("db down"));

            boolean ok = handshake("/ws/ssh/7", "token=good", null, attrs);
            assertThat(ok).isFalse();
        }
    }
}
