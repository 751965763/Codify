package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.JSchUnknownHostKeyException;
import com.jcraft.jsch.KeyPair;
import com.jcraft.jsch.Session;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.config.FileManagerProperties;
import io.github.kevin.codify.service.HostService;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal.Connection;
import io.github.kevin.codify.ssh.DatabaseHostKeyRepository;
import io.github.kevin.codify.ssh.SshHostKeys;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SFTP 统一主机密钥校验")
class SftpFileServiceImplHostKeyTest {

    @Test
    @DisplayName("SFTP 注入统一仓库，未知主机错误包含非默认端口与观测指纹")
    void sftpUsesRepositoryAndReportsUnknownFingerprint() throws Exception {
        HostService hostService = mock(HostService.class);
        HostServiceInternal internal = mock(HostServiceInternal.class);
        DatabaseHostKeyRepository repository = mock(DatabaseHostKeyRepository.class);
        Session session = mock(Session.class);

        HostDTO visible = new HostDTO();
        visible.setId(1L);
        visible.setEnabled(true);
        when(hostService.list(null)).thenReturn(visibleHosts(visible));

        Connection host = new Connection(1L, "root", "10.0.0.4", 2200,
                "PASSWORD", "pw", null, null);
        when(internal.loadDecrypted(42L, 1L)).thenReturn(host);

        byte[] keyBlob = generatePublicKeyBlob();
        when(session.getHostKey()).thenReturn(new HostKey("[10.0.0.4]:2200", keyBlob));
        doThrow(mock(JSchUnknownHostKeyException.class))
                .when(session).connect(anyInt());

        SftpFileServiceImpl service = new SftpFileServiceImpl(
                hostService, internal, new FileManagerProperties(), repository, "yes");
        try (var ignored = mockConstruction(JSch.class,
                (mock, ctx) -> when(mock.getSession(anyString(), anyString(), anyInt())).thenReturn(session));
                var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(42L);
            assertThatThrownBy(() -> service.list(1L, "/", 1, 20, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("host=10.0.0.4")
                    .hasMessageContaining("port=2200")
                    .hasMessageContaining("observed " + SshHostKeys.sha256(keyBlob));
            verify(session).setConfig("StrictHostKeyChecking", "yes");
            ignored.constructed().forEach(jsch -> verify(jsch).setHostKeyRepository(repository));
            verify(session).disconnect();
        }
    }

    private static java.util.List<HostDTO> visibleHosts(HostDTO host) {
        return java.util.List.of(host);
    }

    private static byte[] generatePublicKeyBlob() throws JSchException {
        KeyPair keyPair = KeyPair.genKeyPair(new JSch(), KeyPair.RSA, 1024);
        try {
            return keyPair.getPublicKeyBlob();
        } finally {
            keyPair.dispose();
        }
    }
}
