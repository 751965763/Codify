package io.github.kevin.codify.ssh;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal.Connection;
import io.github.kevin.codify.web.dto.req.ConnectionRequest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * SSH 建连失败与连接生命周期的离线测试。
 *
 * <p>主机模式和 ad-hoc 模式参数化运行；所有 JSch 对象均为 mock，读线程由可控执行器手动驱动。
 * 重复 key 时旧连接立即关闭，旧读线程只能清理自身，不能影响替代连接。
 */
@DisplayName("SshSessionManager 失败路径与生命周期")
class SshSessionManagerLifecycleTest {

    private static final Long HOST_ID = 7L;
    private static final Long USER_ID = 11L;
    private static final Long PRACTICE_SESSION_ID = 42L;
    private static final String WS_SESSION_ID = "ws-1";

    private enum ConnectionMode {
        HOST,
        INLINE
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("瞬时 JSchException 后重试成功，每次创建新 JSch 和 Session")
    void transientFailureThenSuccessUsesFreshSessions(ConnectionMode mode) throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(mode, executor);
        Session failedSession = connectedSession();
        Session successfulSession = connectedSession();
        ChannelShell channel = successfulChannel(new ByteArrayInputStream(new byte[0]));
        when(successfulSession.openChannel("shell")).thenReturn(channel);
        doThrow(new JSchException("connection reset by peer"))
                .when(failedSession)
                .connect(10000);

        try (MockedConstruction<JSch> ignored = mockJsch(failedSession, successfulSession)) {
            connect(context);

            assertThat(context.manager().get(context.key())).isNotNull();
            assertThat(ignored.constructed()).hasSize(2).doesNotHaveDuplicates();
            verify(failedSession).connect(10000);
            verify(failedSession).disconnect();
            verify(successfulSession).connect(10000);
            verify(successfulSession, never()).disconnect();
            verify(channel).connect(5000);
            assertThat(executor.tasks).hasSize(1);

            context.manager().disconnect(context.key());
            verify(successfulSession).disconnect();
        }
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("Auth fail 立即失败，不重试且不注册连接")
    void authFailureDoesNotRetry(ConnectionMode mode) throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(mode, executor);
        Session session = connectedSession();
        doThrow(new JSchException("Auth fail")).when(session).connect(10000);

        try (MockedConstruction<JSch> ignored = mockJsch(session)) {
            assertThatThrownBy(() -> connect(context))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Auth fail");

            assertThat(ignored.constructed()).hasSize(1);
            verify(session).connect(10000);
            verify(session).disconnect();
            assertThat(context.manager().get(context.key())).isNull();
            assertThat(executor.tasks).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("三次瞬时失败后断开每个已创建 Session，且不注册连接")
    void exhaustedRetriesDisconnectEveryCreatedSession(ConnectionMode mode) throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(mode, executor);
        Session first = connectedSession();
        Session second = connectedSession();
        Session third = connectedSession();
        for (Session session : List.of(first, second, third)) {
            doThrow(new JSchException("connection timeout")).when(session).connect(10000);
        }

        try (MockedConstruction<JSch> ignored = mockJsch(first, second, third)) {
            assertThatThrownBy(() -> connect(context))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("connection timeout");

            assertThat(ignored.constructed()).hasSize(3).doesNotHaveDuplicates();
            for (Session session : List.of(first, second, third)) {
                verify(session).connect(10000);
                verify(session).disconnect();
            }
            assertThat(context.manager().get(context.key())).isNull();
            assertThat(executor.tasks).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("openChannel 失败时断开已建连 Session，且不注册连接")
    void openChannelFailureDisconnectsSessionWithoutRegistration(ConnectionMode mode) throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(mode, executor);
        Session session = connectedSession();
        when(session.openChannel("shell")).thenThrow(new JSchException("session is down"));

        try (MockedConstruction<JSch> ignored = mockJsch(session)) {
            assertThatThrownBy(() -> connect(context))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("session is down");

            assertThat(ignored.constructed()).hasSize(1);
            verify(session).connect(10000);
            verify(session).disconnect();
            assertThat(context.manager().get(context.key())).isNull();
            assertThat(executor.tasks).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("channel.connect 失败时断开 Session，且不注册连接")
    void channelConnectFailureDisconnectsSessionWithoutRegistration(ConnectionMode mode) throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(mode, executor);
        Session session = connectedSession();
        ChannelShell channel = mock(ChannelShell.class);
        when(session.openChannel("shell")).thenReturn(channel);
        doThrow(new JSchException("channel connection failed"))
                .when(channel)
                .connect(5000);

        try (MockedConstruction<JSch> ignored = mockJsch(session)) {
            assertThatThrownBy(() -> connect(context))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("channel connection failed");

            assertThat(ignored.constructed()).hasSize(1);
            verify(session).connect(10000);
            verify(channel).connect(5000);
            verify(session).disconnect();
            assertThat(context.manager().get(context.key())).isNull();
            assertThat(executor.tasks).isEmpty();
        }
    }

    @Test
    @DisplayName("读线程 EOF 后移除连接、关闭资源、发送 disconnected 且仅评分一次")
    void readerEofCleansUpAndFinishesPracticeOnce() throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(ConnectionMode.HOST, executor);
        InputStream input = mock(InputStream.class);
        when(input.read(any(byte[].class))).thenReturn(-1);
        ChannelShell channel = successfulChannel(input);
        Session session = connectedSession();
        when(session.openChannel("shell")).thenReturn(channel);

        try (MockedConstruction<JSch> ignored = mockJsch(session)) {
            connect(context);
            SshConnection connection = context.manager().get(context.key());
            assertThat(connection).isNotNull();

            executor.tasks.removeFirst().run();

            assertThat(context.manager().get(context.key())).isNull();
            assertThat(connection.isFinished()).isTrue();
            verify(channel).disconnect();
            verify(session).disconnect();
            verify(context.practiceService()).finishSession(PRACTICE_SESSION_ID);
            ArgumentCaptor<TextMessage> message = ArgumentCaptor.forClass(TextMessage.class);
            verify(context.wsSession()).sendMessage(message.capture());
            assertThat(message.getValue().getPayload())
                    .contains("\"type\":\"status\"", "\"state\":\"disconnected\"");

            context.manager().disconnect(context.key());
            context.manager().disconnect(context.key());
            verify(context.practiceService(), times(1)).finishSession(PRACTICE_SESSION_ID);
            verifyNoMoreInteractions(context.practiceService());
        }
    }

    @Test
    @DisplayName("读线程 IOException 后移除连接、关闭资源、发送 error 且仅评分一次")
    void readerIOExceptionCleansUpAndFinishesPracticeOnce() throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(ConnectionMode.HOST, executor);
        InputStream input = mock(InputStream.class);
        when(input.read(any(byte[].class))).thenThrow(new IOException("read failed"));
        ChannelShell channel = successfulChannel(input);
        Session session = connectedSession();
        when(session.openChannel("shell")).thenReturn(channel);

        try (MockedConstruction<JSch> ignored = mockJsch(session)) {
            connect(context);
            SshConnection connection = context.manager().get(context.key());
            assertThat(connection).isNotNull();

            executor.tasks.removeFirst().run();

            assertThat(context.manager().get(context.key())).isNull();
            assertThat(connection.isFinished()).isTrue();
            verify(input).read(any(byte[].class));
            verify(channel).disconnect();
            verify(session).disconnect();
            verify(context.practiceService()).finishSession(PRACTICE_SESSION_ID);
            ArgumentCaptor<TextMessage> message = ArgumentCaptor.forClass(TextMessage.class);
            verify(context.wsSession()).sendMessage(message.capture());
            assertThat(message.getValue().getPayload())
                    .contains("\"type\":\"status\"", "\"state\":\"error\"", "读取输出失败: read failed");

            context.manager().disconnect(context.key());
            verify(context.practiceService(), times(1)).finishSession(PRACTICE_SESSION_ID);
            verifyNoMoreInteractions(context.practiceService());
        }
    }

    @Test
    @DisplayName("读线程阻塞时显式断开，资源只关闭一次且评分最多一次")
    void explicitDisconnectWhileReaderIsBlockedScoresAtMostOnce() throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(ConnectionMode.HOST, executor);
        CountDownLatch readStarted = new CountDownLatch(1);
        CountDownLatch allowEof = new CountDownLatch(1);
        InputStream input = new InputStream() {
            @Override
            public int read() {
                return -1;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                readStarted.countDown();
                try {
                    if (!allowEof.await(2, TimeUnit.SECONDS)) {
                        throw new IOException("timed out waiting for test release");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("interrupted", e);
                }
                return -1;
            }
        };
        ChannelShell channel = successfulChannel(input);
        Session session = connectedSession();
        when(session.openChannel("shell")).thenReturn(channel);

        try (MockedConstruction<JSch> ignored = mockJsch(session)) {
            connect(context);
            SshConnection connection = context.manager().get(context.key());
            assertThat(connection).isNotNull();
            Runnable reader = executor.tasks.removeFirst();
            AtomicReference<Throwable> readerFailure = new AtomicReference<>();
            Thread readerThread = Thread.ofVirtual().start(() -> {
                try {
                    reader.run();
                } catch (Throwable failure) {
                    readerFailure.set(failure);
                }
            });

            assertThat(readStarted.await(2, TimeUnit.SECONDS)).isTrue();
            context.manager().disconnect(context.key());
            allowEof.countDown();

            readerThread.join(2000);
            assertThat(readerThread.isAlive()).isFalse();
            assertThat(readerFailure.get()).isNull();
            assertThat(context.manager().get(context.key())).isNull();
            assertThat(connection.isFinished()).isTrue();
            verify(channel, times(1)).disconnect();
            verify(session, times(1)).disconnect();
            verify(context.practiceService(), times(1)).finishSession(PRACTICE_SESSION_ID);
            verifyNoMoreInteractions(context.practiceService());
        } finally {
            allowEof.countDown();
        }
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("重复 key 替换映射时立即关闭旧连接，新连接保持可用")
    void duplicateKeyClosesPreviousConnection(ConnectionMode mode) throws Exception {
        DuplicateFixtures fixtures = connectDuplicate(mode);

        assertThat(fixtures.context().manager().get(fixtures.context().key()))
                .isSameAs(fixtures.replacement())
                .isNotSameAs(fixtures.original());
        verify(fixtures.originalSession()).disconnect();
        verify(fixtures.originalChannel()).disconnect();
        verify(fixtures.replacementSession(), never()).disconnect();
        verify(fixtures.replacementChannel(), never()).disconnect();
        if (mode == ConnectionMode.HOST) {
            assertThat(fixtures.original().isFinished()).isTrue();
            assertThat(fixtures.replacement().isFinished()).isTrue();
            verify(fixtures.context().practiceService()).finishSession(PRACTICE_SESSION_ID);
        } else {
            assertThat(fixtures.replacement().isFinished()).isFalse();
            verifyNoInteractions(fixtures.context().practiceService());
        }

        fixtures.context().manager().disconnect(fixtures.context().key());

        verify(fixtures.replacementSession()).disconnect();
        verify(fixtures.replacementChannel()).disconnect();
        verify(fixtures.originalSession()).disconnect();
        verify(fixtures.originalChannel()).disconnect();
        if (mode == ConnectionMode.HOST) {
            verify(fixtures.context().practiceService()).finishSession(PRACTICE_SESSION_ID);
        } else {
            verifyNoInteractions(fixtures.context().practiceService());
        }
    }

    @ParameterizedTest
    @EnumSource(ConnectionMode.class)
    @DisplayName("旧读线程 EOF 不移除或关闭替代连接")
    void staleReaderDoesNotRemoveReplacementConnection(ConnectionMode mode) throws Exception {
        DuplicateFixtures fixtures = connectDuplicate(mode);

        fixtures.originalReader().run();

        assertThat(fixtures.context().manager().get(fixtures.context().key()))
                .isSameAs(fixtures.replacement());
        verify(fixtures.replacementSession(), never()).disconnect();
        verify(fixtures.replacementChannel(), never()).disconnect();
        verify(fixtures.originalSession()).disconnect();
        verify(fixtures.originalChannel()).disconnect();
        if (mode == ConnectionMode.HOST) {
            assertThat(fixtures.original().isFinished()).isTrue();
            assertThat(fixtures.replacement().isFinished()).isTrue();
            verify(fixtures.context().practiceService()).finishSession(PRACTICE_SESSION_ID);
        } else {
            assertThat(fixtures.replacement().isFinished()).isFalse();
            verifyNoInteractions(fixtures.context().practiceService());
        }

        fixtures.context().manager().disconnect(fixtures.context().key());
        verify(fixtures.replacementSession()).disconnect();
        verify(fixtures.replacementChannel()).disconnect();
        if (mode == ConnectionMode.HOST) {
            verify(fixtures.context().practiceService()).finishSession(PRACTICE_SESSION_ID);
        }
    }

    private static TestContext newContext(ConnectionMode mode, ExecutorService executor) {
        HostServiceInternal hostService = mock(HostServiceInternal.class);
        Connection host = new Connection(HOST_ID, "root", "10.0.0.8", 2222,
                "PASSWORD", "pw", null, null);
        when(hostService.loadDecrypted(USER_ID, HOST_ID)).thenReturn(host);

        PracticeService practiceService = mock(PracticeService.class);
        SshSessionManager manager =
                new SshSessionManager(
                        executor,
                        mock(HostMapper.class),
                        hostService,
                        practiceService,
                        mock(DatabaseHostKeyRepository.class),
                        "yes");
        WebSocketSession wsSession = mock(WebSocketSession.class);
        when(wsSession.isOpen()).thenReturn(true);
        Long practiceSessionId = mode == ConnectionMode.HOST ? PRACTICE_SESSION_ID : null;
        String key =
                mode == ConnectionMode.HOST
                        ? manager.buildKey(HOST_ID, WS_SESSION_ID)
                        : manager.buildAdhocKey(WS_SESSION_ID);
        return new TestContext(mode, manager, practiceService, wsSession, key, practiceSessionId);
    }

    private static void connect(TestContext context) {
        if (context.mode() == ConnectionMode.HOST) {
            context.manager()
                    .connect(
                            HOST_ID,
                            WS_SESSION_ID,
                            context.wsSession(),
                            context.practiceSessionId(),
                            USER_ID);
        } else {
            ConnectionRequest request = new ConnectionRequest();
            request.setHost("10.0.0.8");
            request.setPort(2222);
            request.setUsername("root");
            request.setAuthType("PASSWORD");
            request.setPassword("pw");
            context.manager().connectInline(request, WS_SESSION_ID, context.wsSession());
        }
    }

    private static Session connectedSession() {
        Session session = mock(Session.class);
        when(session.isConnected()).thenReturn(true);
        return session;
    }

    private static ChannelShell successfulChannel(InputStream input) throws IOException {
        ChannelShell channel = mock(ChannelShell.class);
        when(channel.getOutputStream()).thenReturn(new ByteArrayOutputStream());
        when(channel.getInputStream()).thenReturn(input);
        when(channel.isConnected()).thenReturn(true);
        return channel;
    }

    private static MockedConstruction<JSch> mockJsch(Session... sessions) {
        ArrayDeque<Session> queue = new ArrayDeque<>(List.of(sessions));
        return mockConstruction(
                JSch.class,
                (jsch, context) ->
                        when(jsch.getSession(anyString(), anyString(), anyInt()))
                                .thenAnswer(invocation -> queue.removeFirst()));
    }

    private static DuplicateFixtures connectDuplicate(ConnectionMode mode) throws Exception {
        QueueExecutor executor = new QueueExecutor();
        TestContext context = newContext(mode, executor);
        Session originalSession = connectedSession();
        Session replacementSession = connectedSession();
        ChannelShell originalChannel =
                successfulChannel(new ByteArrayInputStream(new byte[0]));
        ChannelShell replacementChannel =
                successfulChannel(new ByteArrayInputStream(new byte[0]));
        when(originalSession.openChannel("shell")).thenReturn(originalChannel);
        when(replacementSession.openChannel("shell")).thenReturn(replacementChannel);

        try (MockedConstruction<JSch> ignored = mockJsch(originalSession, replacementSession)) {
            connect(context);
            SshConnection original = context.manager().get(context.key());
            connect(context);
            SshConnection replacement = context.manager().get(context.key());
            assertThat(original).isNotNull();
            assertThat(replacement).isNotNull();
            return new DuplicateFixtures(
                    context,
                    executor.tasks.removeFirst(),
                    original,
                    replacement,
                    originalSession,
                    replacementSession,
                    originalChannel,
                    replacementChannel);
        }
    }

    private record TestContext(
            ConnectionMode mode,
            SshSessionManager manager,
            PracticeService practiceService,
            WebSocketSession wsSession,
            String key,
            Long practiceSessionId) {}

    private record DuplicateFixtures(
            TestContext context,
            Runnable originalReader,
            SshConnection original,
            SshConnection replacement,
            Session originalSession,
            Session replacementSession,
            ChannelShell originalChannel,
            ChannelShell replacementChannel) {}

    /** 只排队、不自动执行读线程，避免连接在断言前被 EOF 清理。 */
    private static final class QueueExecutor extends AbstractExecutorService {
        private final List<Runnable> tasks = new ArrayList<>();
        private boolean shutdown;

        @Override
        public void execute(Runnable command) {
            if (shutdown) {
                throw new RejectedExecutionException();
            }
            tasks.add(command);
        }

        @Override
        public void shutdown() {
            shutdown = true;
        }

        @Override
        public List<Runnable> shutdownNow() {
            shutdown = true;
            List<Runnable> pending = List.copyOf(tasks);
            tasks.clear();
            return pending;
        }

        @Override
        public boolean isShutdown() {
            return shutdown;
        }

        @Override
        public boolean isTerminated() {
            return shutdown && tasks.isEmpty();
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return isTerminated();
        }
    }
}
