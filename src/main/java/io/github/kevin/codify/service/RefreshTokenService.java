package io.github.kevin.codify.service;

/**
 * 刷新令牌服务（FR-01-02）。
 *
 * <p>明文令牌只出现在 HttpOnly Cookie，服务端仅存 SHA-256 摘要；
 * 每次刷新轮换（旧令牌立即作废），支持主动撤销。
 */
public interface RefreshTokenService {

    /**
     * 为用户签发新刷新令牌。
     *
     * @param userId 用户 ID
     * @return 明文刷新令牌（写入 Cookie）
     */
    String issue(Long userId);

    /**
     * 在同一事务内消费旧刷新令牌并签发替代令牌，避免与主动撤销竞态。
     *
     * @param presentedToken 客户端提交的明文令牌
     * @return 归属用户 ID 与新令牌；令牌无效/过期/已撤销返回 {@code null}
     */
    RotationResult rotateAndIssue(String presentedToken);

    record RotationResult(Long userId, String refreshToken) {
    }

    /**
     * 撤销某用户全部刷新令牌（登出、改密场景）。
     */
    void revokeAll(Long userId);

    int deleteExpired(int batchSize);
}
