package io.github.kevin.codify.web.vo;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 主机密钥查询响应；不返回公钥正文，更不包含任何连接凭据。 */
@Getter
@Setter
public class SshKnownHostVO {

    private Long id;
    private String host;
    private int port;
    private String algorithm;
    private String fingerprint;
    private LocalDateTime registeredAt;
    private Long registeredBy;
}
