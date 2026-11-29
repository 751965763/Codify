package io.github.kevin.codify.ide;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * code-server 子域访问鉴权端点（仅供 nginx auth_request 内部调用）。
 *
 * <p>请求来自 nginx 子请求，不携带登录态，因此该路径在 SaToken 拦截器中放行；
 * 真正的凭证是后端签发的 HMAC 短期令牌（命名空间绑定 + 有效期）。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/ide")
@RequiredArgsConstructor
public class IdeAuthorizeController {

    private final IdeSessionService sessionService;
    private final IdeProperties properties;

    /** nginx auth_request：2xx 放行，401 拒绝。 */
    @GetMapping("/authorize")
    public ResponseEntity<Void> authorize(
            @RequestParam("ns") String namespace,
            @RequestParam(value = "t", required = false) String token) {
        if (!properties.isEnabled()) {
            log.debug("[ide-auth] IDE 总开关关闭（codify.ide.enabled=false），拒绝 ns={}", namespace);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!sessionService.verify(namespace, token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok().build();
    }
}
