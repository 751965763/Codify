package io.github.kevin.codify.ssh;

import io.github.kevin.codify.service.ExamAccessService;
import io.github.kevin.codify.service.ExamSessionService;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.web.dto.req.ConnectionRequest;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * SSH 终端 WebSocket 处理器。
 *
 * <p>职责：
 * <ul>
 *   <li><b>主机模式</b>（{@code /ws/ssh/{hostId}}）：建连后开练习会话（{@link PracticeService#startSession}）
 *       并触发 {@link SshSessionManager#connect}，再向客户端发送 connecting / connected 状态；</li>
 *   <li><b>ad-hoc 模式</b>（{@code /ws/ssh/adhoc}）：握手仅校验 token + {@code ssh:connect}，建连后
 *       <b>不</b>开练习会话、<b>不</b>立即连接，等待客户端首条 {@code connect} 消息携带内联凭据，
 *       再触发 {@link SshSessionManager#connectInline}；</li>
 *   <li>解析客户端消息：input→写入 SSH 通道（主机模式记命令）、resize→调整 PTY 尺寸；</li>
 *   <li>连接关闭 / 传输错误 / 连接失败时清理 SSH 连接；ad-hoc 模式因 practiceSessionId 为 null，断开时不评分。</li>
 * </ul>
 */
@Component
public class SshWebSocketHandler extends TextWebSocketHandler {

    private static final String MODE_ADHOC = "adhoc";

    private final SshSessionManager sshSessionManager;
    private final PracticeService practiceService;
    private final ExamAccessService examAccessService;
    private final ExamSessionService examSessionService;

    public SshWebSocketHandler(SshSessionManager sshSessionManager, PracticeService practiceService,
                               ExamAccessService examAccessService) {
        this(sshSessionManager, practiceService, examAccessService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SshWebSocketHandler(SshSessionManager sshSessionManager, PracticeService practiceService,
                               ExamAccessService examAccessService,
                               ExamSessionService examSessionService) {
        this.sshSessionManager = sshSessionManager;
        this.practiceService = practiceService;
        this.examAccessService = examAccessService;
        this.examSessionService = examSessionService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String mode = (String) session.getAttributes().get("mode");
        if (MODE_ADHOC.equals(mode)) {
            // ad-hoc：仅完成鉴权，等待客户端 connect 消息再建立 SSH 连接（不记练习会话）
            String wsSessionId = session.getId();
            session.getAttributes().put("wsSessionId", wsSessionId);
            sendMessage(session, WsMessages.status("connecting", "等待连接参数..."));
            return;
        }

        Long hostId = (Long) session.getAttributes().get("hostId");
        Long userId = (Long) session.getAttributes().get("userId");
        if (hostId == null || userId == null) {
            sendMessage(session, WsMessages.status("error", "缺少主机或用户信息"));
            return;
        }
        String wsSessionId = session.getId();
        session.getAttributes().put("wsSessionId", wsSessionId);
        String key = sshSessionManager.buildKey(hostId, wsSessionId);

        try {
            validateExamTerminal(session, hostId, userId);
        } catch (Exception e) {
            sendMessage(session, WsMessages.status("error", e.getMessage()));
            closeQuietly(session);
            return;
        }
        Long practiceSessionId = practiceService.findOrStartSession(userId, hostId);
        session.getAttributes().put("practiceSessionId", practiceSessionId);

        sendMessage(session, WsMessages.status("connecting", "正在连接..."));
        try {
            sshSessionManager.connect(hostId, wsSessionId, session, practiceSessionId, userId);
            sendMessage(session, WsMessages.status("connected", "已连接"));
        } catch (Exception e) {
            sendMessage(session, WsMessages.status("error", e.getMessage()));
            safeFinish(practiceSessionId);
            closeQuietly(session);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            String mode = (String) session.getAttributes().get("mode");
            String wsSessionId = (String) session.getAttributes().get("wsSessionId");
            if (wsSessionId == null) {
                sendMessage(session, WsMessages.status("error", "会话未初始化"));
                return;
            }

            if (MODE_ADHOC.equals(mode)) {
                handleAdhocMessage(session, message, wsSessionId);
                return;
            }

            // 主机模式
            Long hostId = (Long) session.getAttributes().get("hostId");
            String key = sshSessionManager.buildKey(hostId, wsSessionId);
            SshConnection conn = sshSessionManager.get(key);
            if (conn == null) {
                sendMessage(session, WsMessages.status("error", "连接不存在或已断开"));
                return;
            }

            ClientMessage clientMessage = ClientMessage.parse(message.getPayload());
            if ("input".equals(clientMessage.getType())) {
                Long terminalHostId = (Long) session.getAttributes().get("hostId");
                Long userId = (Long) session.getAttributes().get("userId");
                validateExamTerminal(session, terminalHostId, userId);
                String data = clientMessage.getData() == null ? "" : clientMessage.getData();
                conn.write(data);
                Long practiceSessionId = (Long) session.getAttributes().get("practiceSessionId");
                if (practiceSessionId != null && !data.isBlank()) {
                    try {
                        practiceService.recordCommand(practiceSessionId, data);
                    } catch (Exception ignored) {
                        // 命令记录失败不影响终端交互
                    }
                }
            } else if ("resize".equals(clientMessage.getType())) {
                if (clientMessage.getCols() != null && clientMessage.getRows() != null) {
                    conn.resize(clientMessage.getCols(), clientMessage.getRows());
                }
            }
        } catch (IOException e) {
            sendMessage(session, WsMessages.status("error", "写入失败: " + e.getMessage()));
        } catch (Exception e) {
            sendMessage(session, WsMessages.status("error", "处理消息失败: " + e.getMessage()));
        }
    }

    /** 处理 ad-hoc 模式下的客户端消息（connect / input / resize）。 */
    private void handleAdhocMessage(WebSocketSession session, TextMessage message, String wsSessionId)
            throws Exception {
        String key = sshSessionManager.buildAdhocKey(wsSessionId);
        SshConnection conn = sshSessionManager.get(key);

        ClientMessage clientMessage = ClientMessage.parse(message.getPayload());
        if ("connect".equals(clientMessage.getType())) {
            if (conn != null) {
                sendMessage(session, WsMessages.status("error", "已处于连接状态"));
                return;
            }
            ConnectionRequest req = new ConnectionRequest();
            req.setHost(clientMessage.getHost());
            req.setPort(clientMessage.getPort());
            req.setUsername(clientMessage.getUsername());
            req.setAuthType(clientMessage.getAuthType());
            req.setPassword(clientMessage.getPassword());
            req.setPrivateKey(clientMessage.getPrivateKey());
            req.setPassphrase(clientMessage.getPassphrase());
            try {
                Long userId = (Long) session.getAttributes().get("userId");
                if (userId == null || examAccessService.hasActiveExam(userId)) {
                    throw new IllegalStateException("考试期间禁止 ad-hoc SSH 连接");
                }
                sshSessionManager.connectInline(req, wsSessionId, session);
                sendMessage(session, WsMessages.status("connected", "已连接"));
            } catch (Exception e) {
                sendMessage(session, WsMessages.status("error", e.getMessage()));
                closeQuietly(session);
            }
            return;
        }

        if (conn == null) {
            sendMessage(session, WsMessages.status("error", "连接不存在或已断开"));
            return;
        }
        if ("input".equals(clientMessage.getType())) {
            String data = clientMessage.getData() == null ? "" : clientMessage.getData();
            conn.write(data);
        } else if ("resize".equals(clientMessage.getType())) {
            if (clientMessage.getCols() != null && clientMessage.getRows() != null) {
                conn.resize(clientMessage.getCols(), clientMessage.getRows());
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        cleanup(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        sendMessage(session, WsMessages.status("error", "传输错误: " + exception.getMessage()));
        cleanup(session);
    }

    private void cleanup(WebSocketSession session) {
        String mode = (String) session.getAttributes().get("mode");
        String wsSessionId = (String) session.getAttributes().get("wsSessionId");
        if (wsSessionId == null) {
            return;
        }
        if (MODE_ADHOC.equals(mode)) {
            sshSessionManager.disconnect(sshSessionManager.buildAdhocKey(wsSessionId));
        } else {
            Long hostId = (Long) session.getAttributes().get("hostId");
            if (hostId != null) {
                sshSessionManager.disconnect(sshSessionManager.buildKey(hostId, wsSessionId));
            }
        }
    }

    private void validateExamTerminal(WebSocketSession session, Long hostId, Long userId) {
        Object examSessionId = session.getAttributes().get("examSessionId");
        if (examSessionId == null) {
            return;
        }
        if (examSessionService == null) {
            throw new IllegalStateException("考试终端校验服务不可用");
        }
        examSessionService.validateTerminalAccess((Long) examSessionId,
                (Long) session.getAttributes().get("examAnswerId"), hostId, userId);
    }

    private void safeFinish(Long practiceSessionId) {
        if (practiceSessionId != null) {
            try {
                practiceService.finishSession(practiceSessionId);
            } catch (Exception ignored) {
                // 评分失败不影响终端提示
            }
        }
    }

    private void closeQuietly(WebSocketSession session) {
        try {
            session.close();
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
    }

    private void sendMessage(WebSocketSession session, String json) {
        synchronized (session) {
            try {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json));
                }
            } catch (IOException e) {
                cleanup(session);
            }
        }
    }
}
