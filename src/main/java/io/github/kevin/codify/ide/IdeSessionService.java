package io.github.kevin.codify.ide;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 容器化 IDE 会话服务（code-server 池化接入）。
 *
 * <p>职责分两块：
 * <ol>
 *   <li>向 sandbox-manager 申请 / 续期 / 释放工作区容器（内部令牌鉴权）；</li>
 *   <li>签发短期 HMAC 访问令牌，供 nginx auth_request 校验 code-server 子域请求。</li>
 * </ol>
 * 容器使用 {@code --auth none} 且不映射宿主端口，唯一入口是 nginx 的 *.code 子域，
 * 因此每个静态资源 / WebSocket 请求都必须能通过 auth_request。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdeSessionService {

    private final IdeProperties properties;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    /** 申请（或复用已运行）工作区容器；失败时抛出业务异常由上层提示。 */
    public void ensure(String namespace) {
        call("POST", "/sessions/ensure", namespace, 120_000);
    }

    /** 心跳续期（前端定时调用，防止闲置回收）。 */
    public void touch(String namespace) {
        call("POST", "/sessions/" + namespace + "/touch", NoneBody.INSTANCE, 5_000);
    }

    /** 主动释放（工作台关闭时调用，尽快腾出并发配额）。 */
    public void release(String namespace) {
        call("POST", "/sessions/" + namespace + "/release", NoneBody.INSTANCE, 15_000);
    }

    /** 生成带短期令牌的 code-server 访问地址（令牌放在子域标签，全请求天然携带）。 */
    public String buildAccessUrl(String namespace) {
        return properties.getUrlTemplate()
                .replace("{namespace}", namespace)
                .replace("{token}", sign(namespace));
    }

    /** 校验 nginx auth_request 带来的令牌（命名空间绑定 + 有效期 + 常量时间比较）。 */
    public boolean verify(String namespace, String token) {
        if (namespace == null || token == null || token.length() <= SIGN_LENGTH) {
            log.debug("[ide-auth] ns={} 令牌长度不合法（len={}）", namespace, token == null ? -1 : token.length());
            return false;
        }
        String expPart = token.substring(0, token.length() - SIGN_LENGTH);
        String sigPart = token.substring(token.length() - SIGN_LENGTH);
        long exp;
        try {
            exp = Long.parseLong(expPart, 36);
        } catch (NumberFormatException e) {
            log.debug("[ide-auth] ns={} expPart={} 不是合法 base36", namespace, expPart);
            return false;
        }
        if (exp < Instant.now().getEpochSecond()) {
            log.debug("[ide-auth] ns={} 令牌已过期 exp={}", namespace, exp);
            return false;
        }
        // 注意：签名端只取 HMAC 前 SIGN_LENGTH 位，校验端必须同样截断后再比较
        byte[] expected = hmac(namespace + "|" + expPart)
                .substring(0, SIGN_LENGTH).getBytes(StandardCharsets.UTF_8);
        byte[] actual = sigPart.getBytes(StandardCharsets.UTF_8);
        boolean ok = MessageDigest.isEqual(expected, actual);
        if (!ok) {
            log.debug("[ide-auth] ns={} 签名不匹配", namespace);
        }
        return ok;
    }

    /** 令牌签名长度：24 位十六进制（96 bit），兼顾 DNS 标签长度与防碰撞强度。 */
    private static final int SIGN_LENGTH = 24;

    /** 令牌格式：{expBase36}{hmacHex 前 24 位}，整体可安全放入 DNS 标签。 */
    private String sign(String namespace) {
        String expPart = Long.toString(
                Instant.now().getEpochSecond() + properties.getTokenTtlSeconds(), 36);
        return expPart + hmac(namespace + "|" + expPart).substring(0, SIGN_LENGTH);
    }

    private String hmac(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    properties.getAuthSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("IDE 令牌签名失败", e);
        }
    }

    /** 内部占位体：sandbox-manager 的 touch/release 不需要请求体。 */
    private enum NoneBody {
        INSTANCE
    }

    private void call(String method, String path, Object body, int timeoutMs) {
        String url = properties.getManagerUrl() + path;
        String json = body instanceof String ns
                ? "{\"namespace\":\"" + ns + "\"}"
                : "{}";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .header("X-Sandbox-Token", properties.getManagerToken())
                .method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                log.warn("沙箱管理服务返回 {}（{} {}）：{}",
                        response.statusCode(), method, path, response.body());
                throw new BusinessException(ApiCode.INTERNAL, "IDE 环境不可用，请稍后重试");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ApiCode.INTERNAL, "IDE 环境启动被中断");
        } catch (Exception e) {
            log.warn("调用沙箱管理服务失败（{} {}）：{}", method, path, e.getMessage());
            throw new BusinessException(ApiCode.INTERNAL, "IDE 环境启动失败：" + e.getMessage());
        }
    }
}
