package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.SshKnownHostRequest;
import io.github.kevin.codify.web.vo.SshKnownHostVO;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** SSH 已知主机密钥管理；写方法只供显式管理员端点调用。 */
public interface SshKnownHostService {

    List<SshKnownHostVO> list();

    SshKnownHostVO get(Long id);

    /** 首次登记；已存在不同密钥时必须改用 update，不能隐式覆盖。 */
    SshKnownHostVO register(SshKnownHostRequest request, Long operatorId);

    /** 管理员核对当前指纹后轮换主机密钥。 */
    SshKnownHostVO update(Long id, SshKnownHostRequest request, Long operatorId);

    /** 管理员核对当前指纹后删除信任记录。 */
    void delete(Long id, String expectedCurrentFingerprint, String reason, Long operatorId);

    /** JSch 连接校验只读入口。 */
    Optional<StoredSshHostKey> findKey(String host, int port);

    /** 供 HostKeyRepository 枚举；不包含任何用户连接凭据。 */
    List<StoredSshHostKey> findAllKeys();

    /** 仓库材料内部投影，避免 Service 公共接口暴露持久化实体。 */
    record StoredSshHostKey(
            Long id,
            String host,
            int port,
            String algorithm,
            byte[] keyBlob,
            String fingerprint,
            LocalDateTime registeredAt,
            Long registeredBy) {}
}
