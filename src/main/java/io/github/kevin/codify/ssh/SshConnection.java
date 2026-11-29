package io.github.kevin.codify.ssh;

import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.Session;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * 单个 SSH 连接封装。
 *
 * <p>持有 JSch {@link Session} 与 {@link ChannelShell}、读写流，以及对应的
 * {@link WebSocketSession} 引用。读线程通过 {@link #send(String)} 将远端输出回写至 WebSocket，
 * 发送前判断 {@link WebSocketSession#isOpen()}。
 *
 * <p>{@code practiceSessionId} 关联本次练习会话，连接断开时用于触发评分落库；
 * {@code finished} 保证评分仅触发一次。
 */
public class SshConnection {

    private final String key;
    private final Session session;
    private final ChannelShell channel;
    private final OutputStream toChannel;
    private final InputStream fromChannel;
    private final WebSocketSession webSocketSession;
    private final Long practiceSessionId;
    private final AtomicBoolean finished = new AtomicBoolean(false);
    private volatile Future<?> readerFuture;

    public SshConnection(
            String key,
            Session session,
            ChannelShell channel,
            OutputStream toChannel,
            InputStream fromChannel,
            WebSocketSession webSocketSession,
            Long practiceSessionId) {
        this.key = key;
        this.session = session;
        this.channel = channel;
        this.toChannel = toChannel;
        this.fromChannel = fromChannel;
        this.webSocketSession = webSocketSession;
        this.practiceSessionId = practiceSessionId;
    }

    /** 向 SSH 通道写入数据（用户按键输入）。 */
    public void write(String data) throws IOException {
        toChannel.write(data.getBytes(StandardCharsets.UTF_8));
        toChannel.flush();
    }

    /** 终端尺寸变更。 */
    public void resize(int cols, int rows) {
        if (channel.isConnected()) {
            channel.setPtySize(rows, cols, 0, 0);
        }
    }

    /** 关闭连接：取消读线程并断开 channel / session。 */
    public void close() {
        if (readerFuture != null) {
            readerFuture.cancel(true);
        }
        try {
            if (channel.isConnected()) {
                channel.disconnect();
            }
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
        try {
            if (session.isConnected()) {
                session.disconnect();
            }
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
    }

    public boolean isOpen() {
        return channel.isConnected() && session.isConnected();
    }

    /**
     * 线程安全地向 WebSocket 发送文本，发送前判断是否仍打开。
     * 以 WebSocketSession 作为锁对象，避免与握手处理器并发发送导致帧错乱。
     */
    public void send(String json) {
        synchronized (webSocketSession) {
            try {
                if (webSocketSession.isOpen()) {
                    webSocketSession.sendMessage(new TextMessage(json));
                }
            } catch (IOException ignored) {
                // 发送失败通常意味着连接已断开，由关闭流程统一清理
            }
        }
    }

    public String getKey() {
        return key;
    }

    /** 关联的练习会话 id（可能为 null，如非练习终端场景）。 */
    public Long getPracticeSessionId() {
        return practiceSessionId;
    }

    /** 评分是否已触发（保证只触发一次）。 */
    public boolean isFinished() {
        return finished.get();
    }

    /** 标记评分已触发。返回是否为本次调用首次触发。 */
    public boolean markFinished() {
        return finished.compareAndSet(false, true);
    }

    public InputStream getFromChannel() {
        return fromChannel;
    }

    public WebSocketSession getWebSocketSession() {
        return webSocketSession;
    }

    public void setReaderFuture(Future<?> readerFuture) {
        this.readerFuture = readerFuture;
    }
}
