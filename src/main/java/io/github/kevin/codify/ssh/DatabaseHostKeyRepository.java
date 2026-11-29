package io.github.kevin.codify.ssh;

import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import io.github.kevin.codify.service.SshKnownHostService;
import io.github.kevin.codify.service.SshKnownHostService.StoredSshHostKey;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * JSch HostKeyRepository 的数据库只读适配器。
 *
 * <p>check 只查询统一仓库；add/remove 永远拒绝，从机制上禁止普通 SSH/SFTP
 * 连接自动信任或改写主机密钥。首次登记与轮换只能经管理员 Service 完成。
 */
@Component
public class DatabaseHostKeyRepository implements HostKeyRepository {

    public static final String REPOSITORY_ID = "codify:ssh_known_host";

    private final SshKnownHostService knownHostService;

    public DatabaseHostKeyRepository(SshKnownHostService knownHostService) {
        this.knownHostService = knownHostService;
    }

    @Override
    public int check(String host, byte[] key) {
        SshHostKeys.Address address = SshHostKeys.parseRepositoryHost(host);
        Optional<StoredSshHostKey> stored = knownHostService.findKey(address.host(), address.port());
        if (stored.isEmpty()) {
            return NOT_INCLUDED;
        }
        StoredSshHostKey expected = stored.get();
        String observedFingerprint = SshHostKeys.sha256(key);
        if (observedFingerprint.equals(expected.fingerprint())
                && Arrays.equals(key, expected.keyBlob())) {
            return OK;
        }
        // 不返回 CHANGED 让 JSch 在非严格配置下继续；任何变化均立即失败关闭。
        throw new SshHostKeyRejectedException(
                SshHostKeys.changedHostMessage(address, key, expected.fingerprint()));
    }

    @Override
    public void add(HostKey hostKey, com.jcraft.jsch.UserInfo userInfo) {
        SshHostKeys.Address address = SshHostKeys.parseRepositoryHost(hostKey.getHost());
        throw new SshHostKeyRejectedException(
                "禁止通过 SSH/SFTP 连接自动登记主机密钥：host=" + address.host()
                        + ", port=" + address.port() + ", observed "
                        + SshHostKeys.sha256(java.util.Base64.getDecoder().decode(hostKey.getKey())));
    }

    @Override
    public void remove(String host, String type) {
        throw autoMutationRejected(host);
    }

    @Override
    public void remove(String host, String type, byte[] key) {
        throw autoMutationRejected(host);
    }

    @Override
    public String getKnownHostsRepositoryID() {
        return REPOSITORY_ID;
    }

    @Override
    public HostKey[] getHostKey() {
        return toHostKeys(knownHostService.findAllKeys());
    }

    @Override
    public HostKey[] getHostKey(String host, String type) {
        if (host == null) {
            return new HostKey[0];
        }
        SshHostKeys.Address address = SshHostKeys.parseRepositoryHost(host);
        return knownHostService.findKey(address.host(), address.port())
                .filter(stored -> type == null || type.equals(stored.algorithm()))
                .map(this::toHostKey)
                .map(key -> new HostKey[] {key})
                .orElseGet(() -> new HostKey[0]);
    }

    private HostKey[] toHostKeys(List<StoredSshHostKey> storedKeys) {
        return storedKeys.stream()
                .map(this::toHostKey)
                .toArray(HostKey[]::new);
    }

    private HostKey toHostKey(StoredSshHostKey stored) {
        try {
            return new HostKey(new SshHostKeys.Address(stored.host(), stored.port()).repositoryHost(),
                    stored.keyBlob());
        } catch (com.jcraft.jsch.JSchException e) {
            throw new SshHostKeyRejectedException("主机密钥仓库数据损坏: id=" + stored.id());
        }
    }

    private SshHostKeyRejectedException autoMutationRejected(String host) {
        return new SshHostKeyRejectedException(
                "禁止通过 SSH/SFTP 连接自动修改主机密钥仓库，host=" + host
                        + "；请联系管理员显式更新。");
    }
}
