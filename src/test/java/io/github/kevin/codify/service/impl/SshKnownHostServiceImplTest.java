package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.KeyPair;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SshKnownHost;
import io.github.kevin.codify.mapper.SshKnownHostMapper;
import io.github.kevin.codify.ssh.SshHostKeys;
import io.github.kevin.codify.web.dto.req.SshKnownHostRequest;
import io.github.kevin.codify.web.vo.SshKnownHostVO;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("SSH 已知主机密钥管理服务")
class SshKnownHostServiceImplTest {

    private static byte[] firstKey;
    private static byte[] secondKey;
    private static String algorithm;

    private final SshKnownHostMapper mapper = mock(SshKnownHostMapper.class);
    private final SshKnownHostServiceImpl service = new SshKnownHostServiceImpl(mapper);

    @BeforeAll
    static void generateKeys() throws JSchException {
        firstKey = generatePublicKeyBlob();
        secondKey = generatePublicKeyBlob();
        algorithm = new HostKey("example.com", firstKey).getType();
    }

    @Test
    @DisplayName("首次显式登记保存 host+port、算法、Base64 与 SHA256，不自动覆盖")
    void registerPersistsExplicitKeyAtNonDefaultPort() {
        when(mapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<SshKnownHost>getArgument(0).setId(7L);
            return 1;
        }).when(mapper).insert(any(SshKnownHost.class));

        SshKnownHostVO result = service.register(request("EXAMPLE.COM", 2222, firstKey, null), 9L);

        ArgumentCaptor<SshKnownHost> captor = ArgumentCaptor.forClass(SshKnownHost.class);
        verify(mapper).insert(captor.capture());
        SshKnownHost saved = captor.getValue();
        assertThat(saved.getHost()).isEqualTo("example.com");
        assertThat(saved.getPort()).isEqualTo(2222);
        assertThat(saved.getAlgorithm()).isEqualTo(algorithm);
        assertThat(saved.getKeyBase64()).isEqualTo(Base64.getEncoder().encodeToString(firstKey));
        assertThat(saved.getFingerprint()).isEqualTo(SshHostKeys.sha256(firstKey));
        assertThat(saved.getRegisteredAt()).isNotNull();
        assertThat(saved.getRegisteredBy()).isEqualTo(9L);
        assertThat(result.getFingerprint()).isEqualTo(saved.getFingerprint());
    }

    @Test
    @DisplayName("已存在不同密钥时首次登记拒绝覆盖，必须走管理员更新")
    void registerRejectsDifferentExistingKey() {
        when(mapper.selectOne(any())).thenReturn(existing("example.com", 22, firstKey));

        assertThatThrownBy(() -> service.register(request("example.com", 22, secondKey, null), 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已登记不同主机密钥");
        verify(mapper, never()).insert(any(SshKnownHost.class));
    }

    @Test
    @DisplayName("密钥轮换必须提供当前指纹，更新后连接校验使用新密钥")
    void updateRotatesOnlyWithCurrentFingerprint() {
        SshKnownHost existing = existing("example.com", 2222, firstKey);
        when(mapper.selectById(5L)).thenReturn(existing);
        when(mapper.updateById(any(SshKnownHost.class))).thenReturn(1);

        SshKnownHostVO result = service.update(
                5L, request("example.com", 2222, secondKey, SshHostKeys.sha256(firstKey)), 10L);

        ArgumentCaptor<SshKnownHost> captor = ArgumentCaptor.forClass(SshKnownHost.class);
        verify(mapper).updateById(captor.capture());
        assertThat(captor.getValue().getKeyBase64())
                .isEqualTo(Base64.getEncoder().encodeToString(secondKey));
        assertThat(result.getFingerprint()).isEqualTo(SshHostKeys.sha256(secondKey));
        assertThat(result.getRegisteredBy()).isEqualTo(10L);
    }

    @Test
    @DisplayName("错误当前指纹拒绝轮换，且不写库")
    void updateRejectsWrongCurrentFingerprint() {
        when(mapper.selectById(5L)).thenReturn(existing("example.com", 22, firstKey));

        assertThatThrownBy(() -> service.update(
                5L, request("example.com", 22, secondKey, SshHostKeys.sha256(secondKey)), 10L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("当前指纹不匹配");
        verify(mapper, never()).updateById(any(SshKnownHost.class));
    }

    @Test
    @DisplayName("删除信任记录同样需要当前指纹")
    void deleteRequiresCurrentFingerprint() {
        when(mapper.selectById(5L)).thenReturn(existing("example.com", 22, firstKey));
        when(mapper.deleteById(5L)).thenReturn(1);

        service.delete(5L, SshHostKeys.sha256(firstKey), "服务器已下线", 10L);

        verify(mapper).deleteById(5L);
    }

    @Test
    @DisplayName("请求算法与公钥内嵌算法不一致时拒绝登记")
    void registerRejectsAlgorithmMismatch() {
        when(mapper.selectOne(any())).thenReturn(null);
        SshKnownHostRequest request = request("example.com", 22, firstKey, null);
        request.setAlgorithm("ssh-ed25519");

        assertThatThrownBy(() -> service.register(request, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("算法与请求 algorithm 不一致");
        verify(mapper, never()).insert(any(SshKnownHost.class));
    }

    @Test
    @DisplayName("查询响应不包含公钥正文或连接凭据")
    void listReturnsSafeProjection() {
        when(mapper.selectList(any())).thenReturn(List.of(existing("example.com", 22, firstKey)));

        List<SshKnownHostVO> result = service.list();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getHost()).isEqualTo("example.com");
        assertThat(result.getFirst().getFingerprint()).isEqualTo(SshHostKeys.sha256(firstKey));
        assertThat(SshKnownHostVO.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .doesNotContain("keyBase64", "password", "privateKey", "passphrase");
    }

    private static SshKnownHost existing(String host, int port, byte[] keyBlob) {
        SshKnownHost entity = new SshKnownHost();
        entity.setId(5L);
        entity.setHost(host);
        entity.setPort(port);
        entity.setAlgorithm(algorithm);
        entity.setKeyBase64(Base64.getEncoder().encodeToString(keyBlob));
        entity.setFingerprint(SshHostKeys.sha256(keyBlob));
        entity.setRegisteredAt(java.time.LocalDateTime.now().minusDays(1));
        entity.setRegisteredBy(9L);
        return entity;
    }

    private static SshKnownHostRequest request(
            String host, int port, byte[] keyBlob, String expectedCurrentFingerprint) {
        SshKnownHostRequest request = new SshKnownHostRequest();
        request.setHost(host);
        request.setPort(port);
        request.setAlgorithm(algorithm);
        request.setPublicKeyBase64(Base64.getEncoder().encodeToString(keyBlob));
        request.setExpectedCurrentFingerprint(expectedCurrentFingerprint);
        request.setReason("从受信任控制台核对后登记");
        return request;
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
