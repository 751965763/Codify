package io.github.kevin.shellforge.ssh;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.entity.AuthType;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.service.HostService;
import io.github.kevin.shellforge.service.PracticeService;
import io.github.kevin.shellforge.web.dto.ConnectionRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
 * 启动输出读取线程（统一使用 {@code sshReadExecutor}）、以及在断开时清理资源。
 *
 * <p>每次练习终端连接都关联一个练习会话（{@code practiceSessionId}），连接断开时由
 * {@link PracticeService#finishSession} 统一评分落库。
 */
@Slf4j
@Service
public class SshSessionManager {

    private final Map<String, SshConnection> connections = new ConcurrentHashMap<>();
    private final ExecutorService readerExecutor;
    private final HostMapper hostMapper;
    private final HostService hostService;
    private final PracticeService practiceService;
    private final String strictHostKeyChecking;

    public SshSessionManager(
            ExecutorService sshReadExecutor,
            HostMapper hostMapper,
            HostService hostService,
            PracticeService practiceService,
            @Value("${shellforge.ssh.strict-host-key-checking:no}") String strictHostKeyChecking) {
        this.readerExecutor = sshReadExecutor;
        this.hostMapper = hostMapper;
        this.hostService = hostService;
        this.practiceService = practiceService;
        this.strictHostKeyChecking = strictHostKeyChecking;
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
        try {
            JSch jsch = new JSch();
            Session session =
                    jsch.getSession(req.getUsername(), req.getHost(), req.getPort() != null ? req.getPort() : 22);

            if (authType == AuthType.KEY) {
                byte[] keyBytes =
                        req.getPrivateKey() == null
                                ? new byte[0]
                                : req.getPrivateKey().getBytes(StandardCharsets.UTF_8);
                byte[] passBytes =
                        req.getPassphrase() == null
                                ? null
                                : req.getPassphrase().getBytes(StandardCharsets.UTF_8);
                jsch.addIdentity("shellforge-adhoc", keyBytes, null, passBytes);
            } else {
                session.setPassword(req.getPassword());
            }

            session.setConfig("StrictHostKeyChecking", strictHostKeyChecking);
            session.setConfig("PreferredAuthentications", "publickey,password");

            try {
                session.connect(10000);

                ChannelShell channel = (ChannelShell) session.openChannel("shell");
                channel.setPty(true);
                channel.setPtyType("xterm");
                channel.connect(5000);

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
                connections.put(key, conn);
                startReading(conn);
            } catch (JSchException | IOException e) {
                try {
                    if (session.isConnected()) {
                        session.disconnect();
                    }
                } catch (Exception ignored) {
                    // 忽略
                }
                throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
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
        Host host = hostService.loadDecrypted(hostId);
        String key = buildKey(hostId, wsSessionId);
        try {
            JSch jsch = new JSch();
            Session session = jsch.getSession(host.getUsername(), host.getIp(), host.getPort());

            if (host.getAuthType() == AuthType.KEY) {
                byte[] keyBytes =
                        host.getPrivateKey() == null
                                ? new byte[0]
                                : host.getPrivateKey().getBytes(StandardCharsets.UTF_8);
                byte[] passBytes =
                        host.getPassphrase() == null
                                ? null
                                : host.getPassphrase().getBytes(StandardCharsets.UTF_8);
                jsch.addIdentity("shellforge-key", keyBytes, null, passBytes);
            } else {
                session.setPassword(host.getPassword());
            }

            session.setConfig("StrictHostKeyChecking", strictHostKeyChecking);
            session.setConfig("PreferredAuthentications", "publickey,password");

            try {
                session.connect(10000);

                ChannelShell channel = (ChannelShell) session.openChannel("shell");
                channel.setPty(true);
                channel.setPtyType("xterm");
                channel.connect(5000);

                SshConnection conn =
                        new SshConnection(
                                key,
                                session,
                                channel,
                                channel.getOutputStream(),
                                channel.getInputStream(),
                                wsSession,
                                practiceSessionId);
                connections.put(key, conn);
                startReading(conn);
            } catch (JSchException | IOException e) {
                // 连接未成功建立：清理已建立的会话，避免资源泄漏
                try {
                    if (session.isConnected()) {
                        session.disconnect();
                    }
                } catch (Exception ignored) {
                    // 忽略
                }
                throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + e.getMessage());
        }
    }

    /** 断开并清理连接（幂等）。若关联练习会话尚未评分，则触发评分落库。 */
    public void disconnect(String key) {
        SshConnection conn = connections.remove(key);
        if (conn != null) {
            if (conn.getPracticeSessionId() != null && conn.markFinished()) {
                try {
                    practiceService.finishSession(conn.getPracticeSessionId());
                } catch (Exception e) {
                    log.warn("练习会话评分失败 sessionId={}: {}", conn.getPracticeSessionId(), e.getMessage());
                }
            }
            conn.close();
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
                                disconnect(conn.getKey());
                            }
                        });
        conn.setReaderFuture(future);
    }
}
