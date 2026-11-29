package io.github.kevin.codify.ssh;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.JSchUnknownHostKeyException;
import com.jcraft.jsch.KeyPair;
import com.jcraft.jsch.Session;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal.Connection;
import io.github.kevin.codify.web.dto.req.ConnectionRequest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * SshSessionManager 连接键测试：buildKey 格式、connect 后 connections 含该 key、disconnect 后移除。
 *
 * <p>为避免真实网络，使用 Mockito 的 {@code mockConstruction(JSch.class)} 拦截 {@code new JSch()}，
 * 并通过一个“不执行任务”的 ExecutorService 让读取线程不实际运行，从而保持连接存活以便断言。
 *
 * <p>构造器签名为 {@code SshSessionManager(Executor, HostMapper, HostServiceInternal, PracticeService,
 * DatabaseHostKeyRepository, String)}；所有连接路径必须注入同一个主机密钥仓库。
 */
@DisplayName("SshSessionManager 连接键生命周期")
class SshSessionManagerKeyTest {

    /** 不实际执行任务的 ExecutorService，保证 connect 后连接保持存活。 */
    private static ExecutorService noopExecutor() {
        return new AbstractExecutorService() {
            @Override
            public void execute(Runnable command) {
                // 故意不执行，使连接不被读取线程立即清理
            }

            @Override
            public void shutdown() {
            }

            @Override
            public List<Runnable> shutdownNow() {
                return List.of();
            }

            @Override
            public boolean isShutdown() {
                return false;
            }

            @Override
            public boolean isTerminated() {
                return false;
            }

            @Override
            public boolean awaitTermination(long timeout, TimeUnit unit) {
                return false;
            }
        };
    }

    @Test
    @DisplayName("buildKey 格式为 hostId:wsSessionId")
    void buildKey_format() {
        SshSessionManager manager =
                new SshSessionManager(
                        noopExecutor(),
                        mock(HostMapper.class),
                        mock(HostServiceInternal.class),
                        mock(PracticeService.class),
                        mock(DatabaseHostKeyRepository.class),
                        "yes");
        assertThat(manager.buildKey(7L, "abc")).isEqualTo("7:abc");
        assertThat(manager.buildKey(1L, "sess")).isEqualTo("1:sess");
    }

    @Test
    @DisplayName("disconnect 移除手工插入的 key（不依赖真实连接）")
    void disconnectRemovesInsertedKey() throws Exception {
        SshSessionManager manager =
                new SshSessionManager(
                        noopExecutor(),
                        mock(HostMapper.class),
                        mock(HostServiceInternal.class),
                        mock(PracticeService.class),
                        mock(DatabaseHostKeyRepository.class),
                        "yes");

        Field field = SshSessionManager.class.getDeclaredField("connections");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, SshConnection> map = (Map<String, SshConnection>) field.get(manager);
        map.put("k1", mock(SshConnection.class));

        assertThat(manager.get("k1")).isNotNull();
        manager.disconnect("k1");
        assertThat(manager.get("k1")).isNull();
    }

    @Test
    @DisplayName("connect 后 connections 含该 key；disconnect 后移除")
    void connectAddsKey_disconnectRemoves() throws Exception {
        HostServiceInternal hostService = mock(HostServiceInternal.class);
        HostMapper hostMapper = mock(HostMapper.class);
        PracticeService practiceService = mock(PracticeService.class);

        Session session = mock(Session.class);
        ChannelShell channel = mock(ChannelShell.class);
        WebSocketSession wsSession = mock(WebSocketSession.class);
        when(wsSession.isOpen()).thenReturn(true);

        when(session.openChannel("shell")).thenReturn(channel);
        when(channel.getOutputStream()).thenReturn(new ByteArrayOutputStream());
        when(channel.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));
        when(channel.isConnected()).thenReturn(true);
        when(session.isConnected()).thenReturn(true);

        Connection host = new Connection(1L, "root", "10.0.0.1", 22,
                "PASSWORD", "pw", null, null);
        when(hostService.loadDecrypted(null, 1L)).thenReturn(host);

        DatabaseHostKeyRepository repository = mock(DatabaseHostKeyRepository.class);
        SshSessionManager manager = new SshSessionManager(
                noopExecutor(), hostMapper, hostService, practiceService, repository, "yes");

        try (var ignored = mockConstruction(JSch.class,
                (mock, ctx) -> when(mock.getSession(anyString(), anyString(), anyInt())).thenReturn(session))) {

            manager.connect(1L, "sess-1", wsSession, null, null);

            String key = manager.buildKey(1L, "sess-1");
            assertThat(manager.get(key)).as("connect 后连接映射应包含该 key").isNotNull();
            verify(session).setConfig("StrictHostKeyChecking", "yes");
            ignored.constructed().forEach(jsch -> verify(jsch).setHostKeyRepository(repository));

            manager.disconnect(key);
            assertThat(manager.get(key)).as("disconnect 后连接映射应移除该 key").isNull();
        }
    }

    @Test
    @DisplayName("ad-hoc SSH 也注入统一仓库并默认严格校验")
    void connectInlineUsesRepositoryAndStrictChecking() throws Exception {
        Session session = mock(Session.class);
        ChannelShell channel = mock(ChannelShell.class);
        WebSocketSession wsSession = mock(WebSocketSession.class);
        when(wsSession.isOpen()).thenReturn(true);
        when(session.openChannel("shell")).thenReturn(channel);
        when(channel.getOutputStream()).thenReturn(new ByteArrayOutputStream());
        when(channel.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));
        when(channel.isConnected()).thenReturn(true);
        when(session.isConnected()).thenReturn(true);

        ConnectionRequest request = new ConnectionRequest();
        request.setHost("10.0.0.2");
        request.setPort(2222);
        request.setUsername("root");
        request.setAuthType("PASSWORD");
        request.setPassword("pw");

        DatabaseHostKeyRepository repository = mock(DatabaseHostKeyRepository.class);
        SshSessionManager manager = new SshSessionManager(
                noopExecutor(), mock(HostMapper.class), mock(HostServiceInternal.class),
                mock(PracticeService.class), repository, "yes");
        try (var ignored = mockConstruction(JSch.class,
                (mock, ctx) -> when(mock.getSession(anyString(), anyString(), anyInt())).thenReturn(session))) {
            manager.connectInline(request, "adhoc-1", wsSession);
            assertThat(manager.get(manager.buildAdhocKey("adhoc-1"))).isNotNull();
            verify(session).setConfig("StrictHostKeyChecking", "yes");
            ignored.constructed().forEach(jsch -> verify(jsch).setHostKeyRepository(repository));
            manager.disconnect(manager.buildAdhocKey("adhoc-1"));
        }
    }

    @Test
    @DisplayName("未知主机错误包含 host/port 和 observed SHA256，且不重试")
    void unknownHostErrorIncludesObservedFingerprint() throws Exception {
        byte[] keyBlob = generatePublicKeyBlob();
        Session session = mock(Session.class);
        when(session.getHostKey()).thenReturn(new HostKey("[10.0.0.3]:2222", keyBlob));
        doThrow(mock(JSchUnknownHostKeyException.class))
                .when(session).connect(anyInt());

        ConnectionRequest request = new ConnectionRequest();
        request.setHost("10.0.0.3");
        request.setPort(2222);
        request.setUsername("root");
        request.setAuthType("PASSWORD");
        request.setPassword("pw");
        SshSessionManager manager = new SshSessionManager(
                noopExecutor(), mock(HostMapper.class), mock(HostServiceInternal.class),
                mock(PracticeService.class), mock(DatabaseHostKeyRepository.class), "yes");

        try (var ignored = mockConstruction(JSch.class,
                (mock, ctx) -> when(mock.getSession(anyString(), anyString(), anyInt())).thenReturn(session))) {
            assertThatThrownBy(() -> manager.connectInline(request, "adhoc-2", mock(WebSocketSession.class)))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(error -> assertThat(((BusinessException) error).getCode()).isEqualTo(40301))
                    .hasMessageContaining("host=10.0.0.3")
                    .hasMessageContaining("port=2222")
                    .hasMessageContaining("observed " + SshHostKeys.sha256(keyBlob));
            verify(session).connect(10000);
        }
    }

    private static byte[] generatePublicKeyBlob() throws JSchException {
        KeyPair keyPair = KeyPair.genKeyPair(new JSch(), KeyPair.RSA, 1024);
        try {
            return keyPair.getPublicKeyBlob();
        } finally {
            keyPair.dispose();
        }
    }
}
