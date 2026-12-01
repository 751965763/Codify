package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.SysRefreshToken;
import io.github.kevin.codify.mapper.SysRefreshTokenMapper;
import io.github.kevin.codify.service.RefreshTokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 刷新令牌服务实现（基于 MySQL 存储；引入 Redis 后可无缝切换存储层）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final SysRefreshTokenMapper refreshTokenMapper;

    /** 有效期（小时），FR-06-08 分享链接默认 7 天一致策略。 */
    @Value("${codify.auth.refresh-token-hours:168}")
    private int refreshTokenHours;

    @Override
    @Transactional
    public String issue(Long userId) {
        return issueToken(userId);
    }

    private String issueToken(Long userId) {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        String raw = HexFormat.of().formatHex(bytes);
        SysRefreshToken token = new SysRefreshToken();
        token.setUserId(userId);
        token.setTokenHash(sha256Hex(raw));
        token.setExpiresAt(LocalDateTime.now().plus(Duration.ofHours(refreshTokenHours)));
        token.setRevoked(0);
        refreshTokenMapper.insert(token);

        refreshTokenMapper.delete(new QueryWrapper<SysRefreshToken>()
                .eq("user_id", userId)
                .eq("revoked", 0)
                .lt("expires_at", LocalDateTime.now()));
        return raw;
    }

    @Override
    @Transactional
    public RotationResult rotateAndIssue(String presentedToken) {
        if (presentedToken == null || presentedToken.isBlank()) {
            return null;
        }
        String hash = sha256Hex(presentedToken);
        LocalDateTime now = LocalDateTime.now();
        if (refreshTokenMapper.consumeIfActive(hash, now) != 1) {
            return null;
        }
        SysRefreshToken stored = refreshTokenMapper.selectOne(
                new QueryWrapper<SysRefreshToken>().eq("token_hash", hash));
        if (stored == null || stored.getUserId() == null) {
            return null;
        }
        return new RotationResult(stored.getUserId(), issueToken(stored.getUserId()));
    }

    @Override
    @Transactional
    public void revokeAll(Long userId) {
        SysRefreshToken update = new SysRefreshToken();
        update.setRevoked(1);
        refreshTokenMapper.update(update, new QueryWrapper<SysRefreshToken>()
                .eq("user_id", userId)
                .eq("revoked", 0));
    }

    @Override
    @Transactional
    public int deleteExpired(int batchSize) {
        if (batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("清理批量必须在 1-1000 之间");
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        List<SysRefreshToken> expired = refreshTokenMapper.selectList(
                new QueryWrapper<SysRefreshToken>()
                        .and(query -> query.lt("expires_at", cutoff)
                                .or(revoked -> revoked.eq("revoked", 1)
                                        .lt("created_at", cutoff)))
                        .orderByAsc("id").last("LIMIT " + batchSize));
        if (expired.isEmpty()) {
            return 0;
        }
        return refreshTokenMapper.deleteByIds(expired.stream().map(SysRefreshToken::getId).toList());
    }

    private String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
