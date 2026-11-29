package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.HostConvertMapper;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.security.CryptoService;
import io.github.kevin.codify.web.dto.req.HostUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("HostService 主机归属授权")
class HostServiceAuthorizationTest {

    private final HostMapper mapper = mock(HostMapper.class);
    private final CryptoService cryptoService = mock(CryptoService.class);
    private final HostConvertMapper converter = mock(HostConvertMapper.class);
    private final io.github.kevin.codify.service.ExamAccessService examAccessService =
            mock(io.github.kevin.codify.service.ExamAccessService.class);
    private final HostServiceImpl service = new HostServiceImpl(
            mapper, cryptoService, converter, examAccessService);
    private final Host host = new Host();

    @BeforeEach
    void setUp() {
        host.setId(7L);
        host.setUserId(99L);
        host.setName("teacher-host");
        host.setAuthType(io.github.kevin.codify.entity.AuthType.PASSWORD);
        when(mapper.selectById(7L)).thenReturn(host);
        when(examAccessService.isHostAllowedForUser(any(), any())).thenReturn(true);
    }

    @Test
    @DisplayName("未登录查询主机列表时直接拒绝，不使用空用户 ID 查询")
    void listWithoutLogin_rejectedBeforeQuery() {
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);

            assertThatThrownBy(service::list)
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("未登录");
            verifyNoInteractions(mapper, converter);
        }
    }

    @Test
    @DisplayName("非机主读取他人主机 → 拒绝且不返回投影")
    void getOtherUsersHost_rejected() {
        try (var stp = mockStatic(StpUtil.class)) {
            loginAs(stp, 1L, false);
            assertThatThrownBy(() -> service.get(7L)).isInstanceOf(BusinessException.class);
            verifyNoInteractions(converter);
        }
    }

    @Test
    @DisplayName("非机主修改他人主机 → 拒绝且不加密、不写库")
    void updateOtherUsersHost_rejectedBeforeMutation() {
        HostUpdateRequest request = new HostUpdateRequest();
        request.setName("changed");
        request.setPassword("new-secret");
        try (var stp = mockStatic(StpUtil.class)) {
            loginAs(stp, 1L, false);
            assertThatThrownBy(() -> service.update(7L, request)).isInstanceOf(BusinessException.class);
            verifyNoInteractions(cryptoService, converter);
            verify(mapper, never()).updateById(any(Host.class));
            assertThat(host.getName()).isEqualTo("teacher-host");
        }
    }

    @Test
    @DisplayName("非机主删除他人主机 → 拒绝且不写库")
    void deleteOtherUsersHost_rejected() {
        try (var stp = mockStatic(StpUtil.class)) {
            loginAs(stp, 1L, false);
            assertThatThrownBy(() -> service.delete(7L)).isInstanceOf(BusinessException.class);
            verify(mapper, never()).deleteById(any(Long.class));
        }
    }

    @Test
    @DisplayName("非机主加载解密凭据 → 解密前拒绝")
    void decryptOtherUsersHost_rejectedBeforeCrypto() {
        try (var stp = mockStatic(StpUtil.class)) {
            loginAs(stp, 1L, false);
            assertThatThrownBy(() -> service.loadDecrypted(1L, 7L))
                    .isInstanceOf(BusinessException.class);
            verifyNoInteractions(cryptoService);
            verify(examAccessService).isHostSharedForUser(1L, 7L);
        }
    }

    @Test
    @DisplayName("机主可修改自己的主机")
    void ownerCanUpdate() {
        host.setUserId(1L);
        try (var stp = mockStatic(StpUtil.class)) {
            loginAs(stp, 1L, false);
            assertThatCode(() -> service.update(7L, new HostUpdateRequest()))
                    .doesNotThrowAnyException();
            verify(mapper).updateById(host);
        }
    }

    @Test
    @DisplayName("超级管理员可读取他人主机")
    void superAdminCanRead() {
        try (var stp = mockStatic(StpUtil.class)) {
            loginAs(stp, 1L, true);
            assertThatCode(() -> service.get(7L)).doesNotThrowAnyException();
            verify(converter).toDTO(host);
        }
    }

    @Test
    @DisplayName("机主可加载自己的解密凭据，公共返回值不暴露实体")
    void ownerCanDecrypt() {
        host.setUserId(1L);
        host.setUsername("root");
        host.setIp("10.0.0.7");
        host.setPort(2222);
        host.setAuthType(io.github.kevin.codify.entity.AuthType.PASSWORD);
        host.setPasswordEnc("encrypted-password");
        when(cryptoService.decrypt("encrypted-password")).thenReturn("plain-password");

        var connection = service.loadDecrypted(1L, 7L);

        assertThat(connection.id()).isEqualTo(7L);
        assertThat(connection.username()).isEqualTo("root");
        assertThat(connection.ip()).isEqualTo("10.0.0.7");
        assertThat(connection.port()).isEqualTo(2222);
        assertThat(connection.authType()).isEqualTo("PASSWORD");
        assertThat(connection.password()).isEqualTo("plain-password");
        assertThat(connection.toString()).doesNotContain("plain-password");
        assertThat(host.getPassword()).isNull();
        verify(cryptoService).decrypt("encrypted-password");
        verify(cryptoService, org.mockito.Mockito.times(2)).decrypt(null);
        verify(examAccessService, never()).isHostSharedForUser(any(), any());
    }

    @Test
    @DisplayName("考试显式共享后可为非机主加载凭据")
    void examSharedHostCanDecrypt() {
        when(examAccessService.isHostSharedForUser(1L, 7L)).thenReturn(true);
        assertThatCode(() -> service.loadDecrypted(1L, 7L)).doesNotThrowAnyException();
        verify(cryptoService, org.mockito.Mockito.times(3)).decrypt(null);
    }

    @Test
    @DisplayName("停用主机不解密凭据")
    void disabledHostCannotDecrypt() {
        host.setEnabled(false);
        assertThatThrownBy(() -> service.loadDecrypted(1L, 7L))
                .isInstanceOf(BusinessException.class).hasMessage("主机已停用");
        verifyNoInteractions(cryptoService);
    }

    @Test
    @DisplayName("考试范围拒绝时不解密凭据")
    void examDeniedHostCannotDecrypt() {
        host.setUserId(1L);
        when(examAccessService.isHostAllowedForUser(1L, 7L)).thenReturn(false);
        assertThatThrownBy(() -> service.loadDecrypted(1L, 7L))
                .isInstanceOf(BusinessException.class).hasMessage("当前考试不允许连接该主机");
        verifyNoInteractions(cryptoService);
    }

    private void loginAs(org.mockito.MockedStatic<StpUtil> stp, Long userId, boolean superAdmin) {
        stp.when(StpUtil::isLogin).thenReturn(true);
        stp.when(StpUtil::getLoginIdAsLong).thenReturn(userId);
        stp.when(() -> StpUtil.hasRole(userId, "super-admin")).thenReturn(superAdmin);
    }
}
