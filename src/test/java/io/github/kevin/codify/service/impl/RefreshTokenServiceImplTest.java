package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.SysRefreshToken;
import io.github.kevin.codify.mapper.SysRefreshTokenMapper;
import io.github.kevin.codify.service.RefreshTokenService;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import org.apache.ibatis.annotations.Update;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

@DisplayName("刷新令牌存储、有效期与原子轮换")
@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceImplTest {

    @Mock
    private SysRefreshTokenMapper mapper;

    private RefreshTokenServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenServiceImpl(mapper);
        ReflectionTestUtils.setField(service, "refreshTokenHours", 24);
    }

    @Test
    @DisplayName("签发仅持久化 SHA-256 摘要，不存储明文")
    void issueStoresSha256HashInsteadOfPlaintext() {
        String raw = service.issue(7L);

        ArgumentCaptor<SysRefreshToken> captor = ArgumentCaptor.forClass(SysRefreshToken.class);
        verify(mapper).insert(captor.capture());
        SysRefreshToken stored = captor.getValue();
        assertThat(raw).hasSize(64);
        assertThat(stored.getTokenHash()).isEqualTo(sha256Hex(raw)).hasSize(64).isNotEqualTo(raw);
        assertThat(stored.getUserId()).isEqualTo(7L);
        assertThat(stored.getRevoked()).isZero();
    }

    @Test
    @DisplayName("签发按配置有效期过期，且只清理该用户未撤销的过期令牌")
    void issueUsesConfiguredExpiryAndCleansOnlyExpiredActiveTokens() {
        LocalDateTime before = LocalDateTime.now();

        service.issue(7L);

        LocalDateTime after = LocalDateTime.now();
        ArgumentCaptor<SysRefreshToken> tokenCaptor = ArgumentCaptor.forClass(SysRefreshToken.class);
        verify(mapper).insert(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().getExpiresAt())
                .isBetween(before.plusHours(24), after.plusHours(24));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<SysRefreshToken>> wrapperCaptor =
                ArgumentCaptor.forClass(QueryWrapper.class);
        verify(mapper).delete(wrapperCaptor.capture());
        QueryWrapper<SysRefreshToken> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("user_id", "revoked", "expires_at <");
        Collection<Object> params = wrapper.getParamNameValuePairs().values();
        assertThat(params).contains(7L, 0);
        assertThat(params.stream().filter(LocalDateTime.class::isInstance).map(LocalDateTime.class::cast).toList())
                .singleElement().satisfies(now -> assertThat(now).isBetween(before, after));
    }

    @Test
    @DisplayName("null 令牌直接拒绝，不访问 Mapper")
    void rotateRejectsNullWithoutTouchingMapper() {
        assertThat(service.rotateAndIssue(null)).isNull();
        verifyNoInteractions(mapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t\n"})
    @DisplayName("blank 令牌直接拒绝，不访问 Mapper")
    void rotateRejectsBlankWithoutTouchingMapper(String token) {
        assertThat(service.rotateAndIssue(token)).isNull();
        verifyNoInteractions(mapper);
    }

    @Test
    @DisplayName("未知令牌原子更新 0 行，不查询记录")
    void rotateRejectsUnknownTokenWhenConsumptionAffectsZeroRows() {
        String raw = "unknown-token";

        assertThat(service.rotateAndIssue(raw)).isNull();

        verify(mapper).consumeIfActive(eq(sha256Hex(raw)), any(LocalDateTime.class));
        verify(mapper, never()).selectOne(any());
        verify(mapper, never()).updateById(any(SysRefreshToken.class));
    }

    @Test
    @DisplayName("已撤销令牌原子更新 0 行，不查询记录")
    void rotateRejectsRevokedToken() {
        SysRefreshToken stored = storedToken(1, LocalDateTime.now().plusHours(1));
        givenTokenState("revoked-token", stored);

        assertThat(service.rotateAndIssue("revoked-token")).isNull();

        verify(mapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("过期令牌原子更新 0 行，不查询记录")
    void rotateRejectsExpiredToken() {
        SysRefreshToken stored = storedToken(0, LocalDateTime.now().minusMinutes(1));
        givenTokenState("expired-token", stored);

        assertThat(service.rotateAndIssue("expired-token")).isNull();

        verify(mapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("原子更新 1 行后才查询 userId，且不再使用 updateById")
    void rotateConsumesAtomicallyBeforeReadingUserId() {
        String raw = "active-token";
        SysRefreshToken stored = storedToken(0, LocalDateTime.now().plusHours(1));
        givenTokenState(raw, stored);
        when(mapper.selectOne(any())).thenReturn(stored);
        LocalDateTime before = LocalDateTime.now();

        RefreshTokenService.RotationResult result = service.rotateAndIssue(raw);

        LocalDateTime after = LocalDateTime.now();
        assertThat(result).isNotNull();
        assertThat(result.userId()).isEqualTo(42L);
        assertThat(result.refreshToken()).hasSize(64).isNotEqualTo(raw);
        assertThat(stored.getRevoked()).isEqualTo(1);
        ArgumentCaptor<LocalDateTime> nowCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<SysRefreshToken> issuedCaptor = ArgumentCaptor.forClass(SysRefreshToken.class);
        InOrder order = inOrder(mapper);
        order.verify(mapper).consumeIfActive(eq(sha256Hex(raw)), nowCaptor.capture());
        order.verify(mapper).selectOne(any());
        order.verify(mapper).insert(issuedCaptor.capture());
        assertThat(nowCaptor.getValue()).isBetween(before, after);
        assertThat(issuedCaptor.getValue().getUserId()).isEqualTo(42L);
        assertThat(issuedCaptor.getValue().getTokenHash()).isEqualTo(sha256Hex(result.refreshToken()));
        verify(mapper, never()).updateById(any(SysRefreshToken.class));
    }

    @Test
    @DisplayName("原子消费后记录缺失时安全返回 null")
    void rotateReturnsNullWhenConsumedRecordCannotBeRead() {
        when(mapper.consumeIfActive(anyString(), any(LocalDateTime.class))).thenReturn(1);

        assertThat(service.rotateAndIssue("active-token")).isNull();

        verify(mapper).selectOne(any());
    }

    @Test
    @DisplayName("消费旧令牌与签发替代令牌位于同一非只读事务")
    void rotationIsAtomicAndNotReadOnly() throws Exception {
        Method method = RefreshTokenServiceImpl.class.getMethod("rotateAndIssue", String.class);
        Transactional transaction = method.getAnnotation(Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
    }

    @Test
    @DisplayName("原子消费 SQL 位于 Mapper XML，同时限定未撤销和有效期边界")
    void consumptionSqlIncludesRevocationAndExpiryGuards() throws Exception {
        Method method = SysRefreshTokenMapper.class.getMethod(
                "consumeIfActive", String.class, LocalDateTime.class);
        assertThat(method.getAnnotation(Update.class)).isNull();
        String sql = Files.readString(Path.of("src/main/resources/mapper/SysRefreshTokenMapper.xml"))
                .replaceAll("\\s+", " ");
        assertThat(sql).contains("UPDATE sys_refresh_token", "SET revoked = 1",
                "token_hash = #{tokenHash}", "revoked = 0", "expires_at &gt;= #{now}");
    }

    @Test
    @DisplayName("revokeAll 只撤销指定用户仍未撤销的令牌")
    void revokeAllOnlyRevokesActiveTokensForUser() {
        service.revokeAll(7L);

        ArgumentCaptor<SysRefreshToken> updateCaptor = ArgumentCaptor.forClass(SysRefreshToken.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<SysRefreshToken>> wrapperCaptor =
                ArgumentCaptor.forClass(QueryWrapper.class);
        verify(mapper).update(updateCaptor.capture(), wrapperCaptor.capture());
        assertThat(updateCaptor.getValue().getRevoked()).isEqualTo(1);
        assertThat(wrapperCaptor.getValue().getSqlSegment()).contains("user_id", "revoked");
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs().values()).containsExactlyInAnyOrder(7L, 0);
    }

    @Test
    @DisplayName("过期与撤销令牌批量清理有上限和七天宽限，空批次不删除")
    void expiredTokenCleanupIsBoundedAndKeepsReplayHistory() {
        assertThatThrownBy(() -> service.deleteExpired(0))
                .isInstanceOf(IllegalArgumentException.class);
        SysRefreshToken expired = storedToken(0, LocalDateTime.now().minusDays(8));
        when(mapper.selectList(any())).thenReturn(List.of(), List.of(expired));
        when(mapper.deleteByIds(any())).thenReturn(1);
        assertThat(service.deleteExpired(500)).isZero();
        verify(mapper, never()).deleteByIds(any());
        assertThat(service.deleteExpired(500)).isEqualTo(1);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<SysRefreshToken>> wrapperCaptor =
                ArgumentCaptor.forClass(QueryWrapper.class);
        verify(mapper, org.mockito.Mockito.times(2)).selectList(wrapperCaptor.capture());
        QueryWrapper<SysRefreshToken> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("expires_at", "revoked", "created_at", "LIMIT 500");
        verify(mapper).deleteByIds(List.of(9L));
    }

    private void givenTokenState(String raw, SysRefreshToken stored) {
        when(mapper.consumeIfActive(eq(sha256Hex(raw)), any(LocalDateTime.class))).thenAnswer(invocation -> {
            LocalDateTime now = invocation.getArgument(1);
            if (stored.getRevoked() != 0 || stored.getExpiresAt().isBefore(now)) {
                return 0;
            }
            stored.setRevoked(1);
            return 1;
        });
    }

    private SysRefreshToken storedToken(int revoked, LocalDateTime expiresAt) {
        SysRefreshToken token = new SysRefreshToken();
        token.setId(9L);
        token.setUserId(42L);
        token.setTokenHash("stored-hash");
        token.setRevoked(revoked);
        token.setExpiresAt(expiresAt);
        return token;
    }

    private String sha256Hex(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
