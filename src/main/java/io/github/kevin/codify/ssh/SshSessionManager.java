package io.github.kevin.codify.ssh;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.AuthType;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal.Connection;
import io.github.kevin.codify.web.dto.req.ConnectionRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

/**
 * SSH 会话管理器。
 *
 * <p>维护 {@code hostId:wsSessionId -> SshConnection} 的并发映射，负责建立 SSH 连接、
 * 启动输出读取线程（统一使用虚拟线程执行器 {@code sshReadExecutor}）、以及在断开时清理资源。
 *
 * <p>每次练习终端连接都关联一个练习会话（{@code practiceSessionId}），连接断开时由
 * {@link PracticeService#finishSession} 统一评分落库。
 *
 * <p>建连阶段对“瞬时性”失败（对端主动断开、连接重置、超时、sshd banner 交换失败等）做有限重试，
 * 以缓解目标机 sshd {@code MaxStartups} 限流导致的随机丢连；认证失败 / 域名解析失败 / 私钥非法
 * 属于确定性失败，直接抛出不做重试。
 */
@Slf4j
@Service
public class SshSessionManager {

    /** 建连总尝试次数（首次 + 2 次重试）。 */
    private static final int SSH_CONNECT_MAX_ATTEMPTS = 3;

    /** 单次 SSH 握手（TCP + 密钥交换 + 认证）超时，毫秒。与改造前保持一致。 */
    private static final int SSH_CONNECT_TIMEOUT_MS = 10000;

    /** shell 通道建立超时，毫秒。与改造前保持一致。 */
    private static final int SSH_CHANNEL_CONNECT_TIMEOUT_MS = 5000;

    /** 建连失败后的重试间隔，毫秒。 */
    private static final long SSH_CONNECT_RETRY_DELAY_MS = 300L;

    /**
     * 判定为“瞬时性失败”的关键词（小写，包含匹配）。
     *
     * <p>常见来源：目标机 sshd {@code MaxStartups 10:30:100} 在未认证连接过多时随机丢弃握手，
     * 表现为 JSch 抛 {@code connection is closed by foreign host}。
     */
    private static final String[] RETRYABLE_FAILURE_MARKERS = {
        "connection is closed by foreign host",
        "connection reset",
        "socketexception",
        "timeout",
        "timed out",
        "banner"
    };

    /**
     * 判定为“确定性失败”的关键词（小写，包含匹配）。命中则不做任何重试，直接抛出。
     */
    private static final String[] NON_RETRYABLE_FAILURE_MARKERS = {
        "auth fail",
        "auth cancel",
        "unknownhost",
        "unknown host",
        "invalid privatekey",
        "invalid private key"
    };

    private final Map<String, SshConnection> connections = new ConcurrentHashMap<>();
    private final ExecutorService readerExecutor;
    private final HostMapper hostMapper;
    private final HostServiceInternal hostService;
    private final PracticeService practiceService;
    private final String strictHostKeyChecking;
    private final DatabaseHostKeyRepository hostKeyRepository;

    public SshSessionManager(
            ExecutorService sshReadExecutor,
            HostMapper hostMapper,
            HostServiceInternal hostService,
            PracticeService practiceService,
            DatabaseHostKeyRepository hostKeyRepository,
            @Value("${codify.ssh.strict-host-key-checking:yes}") String strictHostKeyChecking) {
        this.readerExecutor = sshReadExecutor;
        this.hostMapper = hostMapper;
        this.hostService = hostService;
        this.practiceService = practiceService;
        this.hostKeyRepository = hostKeyRepository;
        this.strictHostKeyChecking = strictHostKeyChecking;
    }

    /**
     * 单次建连的 Session 构造器。
     *
     * <p>每次重试都必须通过它<strong>新建 JSch 与 Session</strong>——JSch 的 {@link Session}
     * 一旦握手失败即不可复用。
     */
    @FunctionalInterface
    private interface SessionFactory {
        /**
         * 新建并完成认证配置（密码 / 私钥身份、host key 策略）的 Session，此时尚未 connect。
         *
         * @return 未建连的 Session 实例
         * @throws JSchException 本地配置失败（如私钥非法）时抛出
         */
        Session open() throws JSchException;
    }

    /** 生成连接键（基于主机 + WS 会话）。 */
    public String buildKey(Long hostId, String wsSessionId) {
        return hostId + ":" + wsSessionId;
    }

    /** 生成 ad-hoc 连接键（手动连接无 hostId，基于 WS 会话）。 */
    public String buildAdhocKey(String wsSessionId) {
        return "adhoc:" + wsSessionId;
    }

    public SshConnection get(String key) {
        return connections.get(key);
    }

    /**
     * 建立 ad-hoc SSH 连接（内联凭据，不加载主机记录、不记练习会话）。
     *
     * <p>用于终端管理页“新建连接”场景：凭据由客户端在已鉴权 WS 上明文发送，
     * 信任边界与“基于主机记录的 server-side 凭据”一致（均为该用户自身终端）。
     *
     * @param wsSession 对应 WebSocket 会话（用于回写远端输出）
     * @throws BusinessException 连接失败时抛出
     */
    public void connectInline(
            ConnectionRequest req, String wsSessionId, WebSocketSession wsSession) {
        if (req == null
                || req.getHost() == null
                || req.getHost().isBlank()
                || req.getUsername() == null
                || req.getUsername().isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "连接参数不完整（缺少 host 或 username）");
        }
        AuthType authType =
                req.getAuthType() == null ? AuthType.PASSWORD : AuthType.valueOf(req.getAuthType());
        if (authType == AuthType.PASSWORD
                && (req.getPassword() == null || req.getPassword().isBlank())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "密码认证方式下必须填写密码");
        }
        if (authType == AuthType.KEY
                && (req.getPrivateKey() == null || req.getPrivateKey().isBlank())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "密钥认证方式下必须填写私钥");
        }

        String key = buildAdhocKey(wsSessionId);
        int port = req.getPort() != null ? req.getPort() : 22;
        Session session = null;
        try {
            // 每次重试新建 JSch + Session：JSch 的 Session 不能复用已失败的实例。
            SessionFactory factory =
                    () -> {
                        JSch jsch = new JSch();
                        jsch.setHostKeyRepository(hostKeyRepository);
                        Session s = jsch.getSession(req.getUsername(), req.getHost(), port);
                        if (authType == AuthType.KEY) {
                            byte[] keyBytes =
                                    req.getPrivateKey() == null
                                            ? new byte[0]
                                            : req.getPrivateKey().getBytes(StandardCharsets.UTF_8);
                            byte[] passBytes =
                                    req.getPassphrase() == null
                                            ? null
                                            : req.getPassphrase().getBytes(StandardCharsets.UTF_8);
                            jsch.addIdentity("codify-adhoc", keyBytes, null, passBytes);
                        } else {
                            s.setPassword(req.getPassword());
                        }
                        s.setConfig("StrictHostKeyChecking", strictHostKeyChecking);
                        s.setConfig("PreferredAuthentications", "publickey,password");
                        return s;
                    };

            session = openSessionWithRetry(factory, req.getHost(), req.getUsername(), port);

            ChannelShell channel = (ChannelShell) session.openChannel("shell");
            channel.setPty(true);
            channel.setPtyType("xterm");
            channel.connect(SSH_CHANNEL_CONNECT_TIMEOUT_MS);

            // ad-hoc 连接不关联练习会话：practiceSessionId 传 null（断开时不评分）
            SshConnection conn =
                    new SshConnection(
                            key,
                            session,
                            channel,
                            channel.getOutputStream(),
                            channel.getInputStream(),
                            wsSession,
                            null);
            registerConnection(conn);
        } catch (BusinessException e) {
            safeDisconnect(session);
            throw e;
        } catch (JSchException | IOException e) {
            // session.connect() 已成功、但 openChannel/channel.connect 失败：不重试整个握手，
            // 仅清理已建立的会话并抛错。
            safeDisconnect(session);
            throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
        } catch (Exception e) {
            safeDisconnect(session);
            throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
        }
    }

    /**
     * 建立 SSH 连接（内部加载并解密主机凭据）。
     *
     * @param practiceSessionId 关联的练习会话 id（用于断开时评分落库，可空）
     * @param userId            当前练习用户 id（预留扩展，当前未直接使用）
     * @throws BusinessException 连接失败时抛出，由 WebSocket 处理器转换为 error 状态
     */
    public void connect(
            Long hostId,
            String wsSessionId,
            WebSocketSession wsSession,
            Long practiceSessionId,
            Long userId) {
        Connection host = hostService.loadDecrypted(userId, hostId);
        String key = buildKey(hostId, wsSessionId);
        Session session = null;
        try {
            // 每次重试新建 JSch + Session：JSch 的 Session 不能复用已失败的实例。
            SessionFactory factory =
                    () -> {
                        JSch jsch = new JSch();
                        jsch.setHostKeyRepository(hostKeyRepository);
                        Session s = jsch.getSession(host.username(), host.ip(), host.port());
                        if ("KEY".equals(host.authType())) {
                            byte[] keyBytes =
                                    host.privateKey() == null
                                            ? new byte[0]
                                            : host.privateKey().getBytes(StandardCharsets.UTF_8);
                            byte[] passBytes =
                                    host.passphrase() == null
                                            ? null
                                            : host.passphrase().getBytes(StandardCharsets.UTF_8);
                            jsch.addIdentity("codify-key", keyBytes, null, passBytes);
                        } else {
                            s.setPassword(host.password());
                        }
                        s.setConfig("StrictHostKeyChecking", strictHostKeyChecking);
                        s.setConfig("PreferredAuthentications", "publickey,password");
                        return s;
                    };

            session = openSessionWithRetry(factory, host.ip(), host.username(), host.port());

            ChannelShell channel = (ChannelShell) session.openChannel("shell");
            channel.setPty(true);
            channel.setPtyType("xterm");
            channel.connect(SSH_CHANNEL_CONNECT_TIMEOUT_MS);

            SshConnection conn =
                    new SshConnection(
                            key,
                            session,
                            channel,
                            channel.getOutputStream(),
                            channel.getInputStream(),
                            wsSession,
                            practiceSessionId);
            registerConnection(conn);
        } catch (BusinessException e) {
            safeDisconnect(session);
            throw e;
        } catch (JSchException | IOException e) {
            // session.connect() 已成功、但 openChannel/channel.connect 失败：不重试整个握手，
            // 仅清理已建立的会话并抛错。
            safeDisconnect(session);
            throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
        } catch (Exception e) {
            safeDisconnect(session);
            throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
        }
    }

    /**
     * 执行 {@code session.connect()}，对瞬时性失败做有限重试。
     *
     * <p>仅重试握手阶段（{@link Session#connect(int)}）。返回的 Session 已完成握手，
     * 调用方负责后续 {@code openChannel} 与失败清理。
     *
     * @param factory 每次尝试都新建 Session 的工厂
     * @param host    目标主机（仅用于日志）
     * @param username 登录用户名（仅用于日志）
     * @return 握手成功的 Session
     * @throws BusinessException 所有尝试均失败，或失败为确定性错误时抛出
     */
    private Session openSessionWithRetry(SessionFactory factory, String host, String username, int port) {
        JSchException lastError = null;
        for (int attempt = 1; attempt <= SSH_CONNECT_MAX_ATTEMPTS; attempt++) {
            Session session = null;
            try {
                session = factory.open();
                session.connect(SSH_CONNECT_TIMEOUT_MS);
                if (attempt > 1) {
                    log.info(
                            "SSH 建连重试成功：host={}, user={}, 第 {} 次尝试生效",
                            host,
                            username,
                            attempt);
                }
                return session;
            } catch (JSchException e) {
                lastError = e;
                // 上一次尝试的 Session 必须显式断开，避免残留半开连接占用对端 MaxStartups 配额
                safeDisconnect(session);
                boolean canRetry =
                        attempt < SSH_CONNECT_MAX_ATTEMPTS && isRetryableConnectFailure(e);
                if (!canRetry) {
                    throw SshHostKeyErrors.fromJSch(e, session, host, port);
                }
                log.warn(
                        "SSH 建连失败，{}ms 后第 {} 次重试：host={}, err={}",
                        SSH_CONNECT_RETRY_DELAY_MS,
                        attempt + 1,
                        host,
                        e.getMessage());
                if (!sleepBeforeRetry()) {
                    // 线程被中断（例如请求线程取消）：放弃重试
                    throw SshHostKeyErrors.fromJSch(e, session, host, port);
                }
            }
        }
        // 理论不可达：循环内所有分支均已 return 或 throw，此处仅为编译期兜底
        throw new BusinessException(
                ApiCode.INTERNAL,
                "SSH 连接失败: " + (lastError == null ? "未知错误" : lastError.getMessage()));
    }

    /**
     * 判断建连异常是否为瞬时性、值得重试。
     *
     * <p>先匹配确定性失败（认证失败 / 域名解析失败 / 私钥非法），命中即不重试；
     * 再匹配瞬时性关键词。
     *
     * @param error 建连异常
     * @return {@code true} 表示可重试
     */
    private static boolean isRetryableConnectFailure(Throwable error) {
        String haystack = collectErrorMessages(error);
        if (haystack.isEmpty()) {
            return false;
        }
        for (String marker : NON_RETRYABLE_FAILURE_MARKERS) {
            if (haystack.contains(marker)) {
                return false;
            }
        }
        for (String marker : RETRYABLE_FAILURE_MARKERS) {
            if (haystack.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 拼接异常自身及 cause 链的消息（小写），用于关键词匹配。
     *
     * @param error 异常（可为 null）
     * @return 小写消息串，无消息时为空串
     */
    private static String collectErrorMessages(Throwable error) {
        StringBuilder sb = new StringBuilder();
        Throwable current = error;
        int depth = 0;
        while (current != null && depth < 8) {
            String message = current.getMessage();
            if (message != null && !message.isEmpty()) {
                sb.append(message).append(" | ");
            }
            current = current.getCause();
            depth++;
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    /**
     * 重试前休眠。
     *
     * @return {@code true} 正常休眠结束，可以重试；{@code false} 线程被中断，应放弃重试
     */
    private static boolean sleepBeforeRetry() {
        try {
            Thread.sleep(SSH_CONNECT_RETRY_DELAY_MS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("SSH 建连重试等待被中断，放弃重试");
            return false;
        }
    }

    /**
     * 安静地断开 Session（忽略所有异常，null 安全）。
     *
     * @param session 待断开会话，可为 null
     */
    private static void safeDisconnect(Session session) {
        if (session == null) {
            return;
        }
        try {
            if (session.isConnected()) {
                session.disconnect();
            }
        } catch (Exception ignored) {
            // 忽略清理异常
        }
    }

    private void registerConnection(SshConnection conn) {
        SshConnection previous = connections.put(conn.getKey(), conn);
        if (previous != null && previous != conn) {
            closeConnection(previous);
            if (previous.getPracticeSessionId() != null
                    && previous.getPracticeSessionId().equals(conn.getPracticeSessionId())
                    && previous.isFinished()) {
                conn.markFinished();
            }
        }
        try {
            startReading(conn);
        } catch (RuntimeException e) {
            connections.remove(conn.getKey(), conn);
            conn.close();
            throw e;
        }
    }

    private void closeConnection(SshConnection conn) {
        Long practiceSessionId = conn.getPracticeSessionId();
        if (practiceSessionId != null && conn.markFinished()) {
            try {
                practiceService.finishSession(practiceSessionId);
            } catch (Exception e) {
                log.warn("练习会话评分失败 sessionId={}: {}", practiceSessionId, e.getMessage());
            }
        }
        conn.close();
    }

    /** 断开并清理连接（幂等）。若关联练习会话尚未评分，则触发评分落库。 */
    public void disconnect(String key) {
        SshConnection conn = connections.remove(key);
        if (conn != null) {
            closeConnection(conn);
        }
    }

    public void disconnectByExamSession(Long examSessionId) {
        for (SshConnection conn : connections.values()) {
            Object boundSession = conn.getWebSocketSession().getAttributes().get("examSessionId");
            if (examSessionId.equals(boundSession)) {
                conn.send(WsMessages.status("disconnected", "考试已交卷或截止，终端已关闭"));
                disconnect(conn.getKey());
            }
        }
    }

    /** 启动输出读取线程：循环读取远端输出并回写 WebSocket，EOF 时发 disconnected。 */
    private void startReading(SshConnection conn) {
        Future<?> future =
                readerExecutor.submit(
                        () -> {
                            byte[] buf = new byte[8192];
                            try {
                                int n;
                                while ((n = conn.getFromChannel().read(buf)) != -1) {
                                    String data =
                                            new String(buf, 0, n, StandardCharsets.UTF_8);
                                    conn.send(WsMessages.output(data));
                                }
                                conn.send(WsMessages.status("disconnected", "远程主机已关闭连接"));
                            } catch (IOException e) {
                                conn.send(WsMessages.status("error", "读取输出失败: " + e.getMessage()));
                            } finally {
                                if (connections.remove(conn.getKey(), conn)) {
                                    closeConnection(conn);
                                }
                            }
                        });
        conn.setReaderFuture(future);
    }
}
