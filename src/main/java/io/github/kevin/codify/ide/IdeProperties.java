package io.github.kevin.codify.ide;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 容器化 IDE（code-server）配置（codify.ide.*）。
 *
 * <p>教学场景按「实际并发」扩容：只有学生真正打开工作台（GET /workspaces/{id}/ide）
 * 才会向 sandbox-manager 申请容器；工作台心跳续期，闲置由管理服务自动 stop。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.ide")
public class IdeProperties {

    /** 总开关：关闭时所有课程回退到内置 Monaco 编辑器。 */
    private boolean enabled = false;

    /**
     * code-server 访问地址模板，{namespace} 与 {token} 为占位符。
     * compose：http://{namespace}.t{token}.code.localhost:8090
     * （令牌放在子域标签中，静态资源与 WebSocket 请求天然携带，规避第三方 Cookie 策略）。
     */
    private String urlTemplate = "http://{namespace}.t{token}.code.localhost:8090";

    /** 沙箱管理服务地址（仅内网）。 */
    private String managerUrl = "http://sandbox-manager:8091";

    /** 沙箱管理服务内部令牌（与 sandbox-manager 的 SANDBOX_TOKEN 一致）。 */
    private String managerToken;

    /** HMAC 签名密钥：nginx auth_request 校验短期访问令牌。 */
    private String authSecret;

    /** 访问令牌有效期（秒）：默认 8 小时，覆盖一次实验课。 */
    private long tokenTtlSeconds = 28800;

    /** 心跳间隔（秒），前端据此定时续期。 */
    private long heartbeatSeconds = 300;
}
