package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * ad-hoc SSH 连接内联参数（手动新建连接时使用，非基于已有主机记录）。
 *
 * <p>由已通过 Sa-Token 鉴权的 WebSocket 客户端在 {@code connect} 消息中携带，
 * 经 {@link io.github.kevin.shellforge.ssh.SshSessionManager#connectInline} 建立一次性 SSH 会话。
 */
@Getter
@Setter
public class ConnectionRequest {

    /** 主机地址 */
    private String host;

    /** SSH 端口（默认 22） */
    private Integer port;

    /** 登录用户名 */
    private String username;

    /** 认证方式：PASSWORD / KEY */
    private String authType;

    /** 密码（authType=PASSWORD 时必填） */
    private String password;

    /** 私钥内容（authType=KEY 时必填） */
    private String privateKey;

    /** 私钥口令（可选） */
    private String passphrase;
}
