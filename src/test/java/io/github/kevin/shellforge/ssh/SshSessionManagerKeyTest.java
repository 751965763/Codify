package io.github.kevin.shellforge.ssh;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import io.github.kevin.shellforge.entity.AuthType;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.service.HostService;
import io.github.kevin.shellforge.service.PracticeService;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

/**
 * SshSessionManager 连接键测试：buildKey 格式、connect 后 connections 含该 key、disconnect 后移除。
 *
 * <p>为避免真实网络，使用 Mockito 的 {@code mockConstruction(JSch.class)} 拦截 {@code new JSch()}，
 * 并通过一个“不执行任务”的 ExecutorService 让读取线程不实际运行，从而保持连接存活以便断言。
 *
 * <p>构造器签名为 {@code SshSessionManager(Executor, HostMapper, HostService, PracticeService, String)}；
 * {@code readerExecutor} 字段类型为 {@code java.util.concurrent.Executor}（源码即如此），
 * 测试用 {@code ExecutorService} 同样满足该类型约束。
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
                        mock(HostService.class),
                        mock(PracticeService.class),
                        "no");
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
                        mock(HostService.class),
                        mock(PracticeService.class),
                        "no");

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
        HostService hostService = mock(HostService.class);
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

        Host host = new Host();
        host.setUsername("root");
        host.setIp("10.0.0.1");
        host.setPort(22);
        host.setAuthType(AuthType.PASSWORD);
        host.setPassword("pw");
        when(hostService.loadDecrypted(1L)).thenReturn(host);

        SshSessionManager manager =
                new SshSessionManager(noopExecutor(), hostMapper, hostService, practiceService, "no");

        try (var ignored = mockConstruction(JSch.class,
                (mock, ctx) -> when(mock.getSession(anyString(), anyString(), anyInt())).thenReturn(session))) {

            manager.connect(1L, "sess-1", wsSession, null, null);

            String key = manager.buildKey(1L, "sess-1");
            assertThat(manager.get(key)).as("connect 后连接映射应包含该 key").isNotNull();

            manager.disconnect(key);
            assertThat(manager.get(key)).as("disconnect 后连接映射应移除该 key").isNull();
        }
    }
}
