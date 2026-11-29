package io.github.kevin.codify.ssh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.KeyPair;
import io.github.kevin.codify.service.SshKnownHostService;
import io.github.kevin.codify.service.SshKnownHostService.StoredSshHostKey;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("JSch 数据库主机密钥仓库适配器")
class DatabaseHostKeyRepositoryTest {

    private static byte[] firstKey;
    private static byte[] secondKey;
    private static String algorithm;

    private final SshKnownHostService service = mock(SshKnownHostService.class);
    private final DatabaseHostKeyRepository repository = new DatabaseHostKeyRepository(service);

    @BeforeAll
    static void generateKeys() throws JSchException {
        firstKey = generatePublicKeyBlob();
        secondKey = generatePublicKeyBlob();
        algorithm = new HostKey("example.com", firstKey).getType();
    }

    @Test
    @DisplayName("unknown：非默认端口精确查询 host+port，不回退到 22")
    void unknownNonDefaultPortIsNotIncluded() {
        when(service.findKey("example.com", 2222)).thenReturn(Optional.empty());

        assertThat(repository.check("[example.com]:2222", firstKey))
                .isEqualTo(HostKeyRepository.NOT_INCLUDED);
        verify(service).findKey("example.com", 2222);
    }

    @Test
    @DisplayName("unchanged：默认端口与非默认端口均放行")
    void unchangedKeyIsAllowed() {
        when(service.findKey("example.com", 22))
                .thenReturn(Optional.of(stored("example.com", 22, firstKey)));
        when(service.findKey("example.com", 2222))
                .thenReturn(Optional.of(stored("example.com", 2222, firstKey)));

        assertThat(repository.check("example.com", firstKey)).isEqualTo(HostKeyRepository.OK);
        assertThat(repository.check("[example.com]:2222", firstKey)).isEqualTo(HostKeyRepository.OK);
    }

    @Test
    @DisplayName("changed：立即拒绝并报告观测指纹，即使 JSch 配置为 no 也不能降级")
    void changedKeyIsRejectedWithObservedFingerprint() {
        when(service.findKey("example.com", 22))
                .thenReturn(Optional.of(stored("example.com", 22, firstKey)));

        assertThatThrownBy(() -> repository.check("example.com", secondKey))
                .isInstanceOf(SshHostKeyRejectedException.class)
                .hasMessageContaining("host=example.com")
                .hasMessageContaining("port=22")
                .hasMessageContaining("observed " + SshHostKeys.sha256(secondKey))
                .hasMessageContaining("registered " + SshHostKeys.sha256(firstKey));
    }

    @Test
    @DisplayName("add：普通连接自动登记被拒绝，且不调用任何写服务")
    void addIsAlwaysRejected() throws JSchException {
        HostKey observed = new HostKey("[example.com]:2222", firstKey);

        assertThatThrownBy(() -> repository.add(observed, null))
                .isInstanceOf(SshHostKeyRejectedException.class)
                .hasMessageContaining("禁止通过 SSH/SFTP 连接自动登记")
                .hasMessageContaining("host=example.com")
                .hasMessageContaining("port=2222")
                .hasMessageContaining("observed " + SshHostKeys.sha256(firstKey));
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("remove：两种重载均禁止连接路径修改仓库")
    void removeIsAlwaysRejected() {
        assertThatThrownBy(() -> repository.remove("example.com", algorithm))
                .isInstanceOf(SshHostKeyRejectedException.class)
                .hasMessageContaining("禁止通过 SSH/SFTP 连接自动修改");
        assertThatThrownBy(() -> repository.remove("example.com", algorithm, firstKey))
                .isInstanceOf(SshHostKeyRejectedException.class)
                .hasMessageContaining("禁止通过 SSH/SFTP 连接自动修改");
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("getHostKey：按 host+port 与算法返回 JSch 可识别的公钥")
    void getHostKeyFiltersEndpointAndAlgorithm() throws JSchException {
        when(service.findKey("example.com", 2222))
                .thenReturn(Optional.of(stored("example.com", 2222, firstKey)));

        HostKey[] keys = repository.getHostKey("[example.com]:2222", algorithm);
        assertThat(keys).hasSize(1);
        assertThat(keys[0].getHost()).isEqualTo("[example.com]:2222");
        assertThat(keys[0].getType()).isEqualTo(algorithm);
        assertThat(keys[0].getKey()).isEqualTo(new HostKey("[example.com]:2222", firstKey).getKey());
        assertThat(repository.getHostKey("[example.com]:2222", "ssh-ed25519")).isEmpty();
    }

    @Test
    @DisplayName("仓库标识稳定，全部枚举来自统一数据库仓库")
    void repositoryMetadataAndEnumeration() {
        when(service.findAllKeys()).thenReturn(List.of(stored("example.com", 22, firstKey)));

        assertThat(repository.getKnownHostsRepositoryID()).isEqualTo("codify:ssh_known_host");
        assertThat(repository.getHostKey()).hasSize(1);
    }

    private static StoredSshHostKey stored(String host, int port, byte[] keyBlob) {
        return new StoredSshHostKey(1L, host, port, algorithm, keyBlob,
                SshHostKeys.sha256(keyBlob), LocalDateTime.now(), 9L);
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
