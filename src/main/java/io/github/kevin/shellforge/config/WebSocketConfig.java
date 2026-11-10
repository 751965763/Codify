package io.github.kevin.shellforge.config;

import io.github.kevin.shellforge.ssh.HostHandshakeInterceptor;
import io.github.kevin.shellforge.ssh.SshWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket 配置：注册 SSH 终端 WebSocket 端点。
 *
 * <p>端点：{@code /ws/ssh/{hostId}}，并挂载主机存在性握手拦截器。
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final SshWebSocketHandler sshWebSocketHandler;
    private final HostHandshakeInterceptor hostHandshakeInterceptor;

    public WebSocketConfig(
            SshWebSocketHandler sshWebSocketHandler,
            HostHandshakeInterceptor hostHandshakeInterceptor) {
        this.sshWebSocketHandler = sshWebSocketHandler;
        this.hostHandshakeInterceptor = hostHandshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry
                .addHandler(sshWebSocketHandler, "/ws/ssh/{hostId}", "/ws/ssh/adhoc")
                .addInterceptors(hostHandshakeInterceptor)
                .setAllowedOrigins("*");
    }
}
