package io.github.kevin.codify.service.internal;

/**
 * 主机连接内部能力。
 *
 * <p>实体与解密凭据仅用于 SSH/SFTP 建连，不得作为 Controller 公共契约。
 */
public interface HostServiceInternal {

    /** 建连所需的非实体快照，明文凭据只允许本次连接使用。 */
    record Connection(Long id, String username, String ip, int port, String authType,
                      String password, String privateKey, String passphrase) {
        @Override
        public String toString() {
            return "Connection[id=" + id + ", username=" + username + ", ip=" + ip
                    + ", port=" + port + ", authType=" + authType + "]";
        }
    }

    /** 校验当前用户的主机访问与考试范围，不返回解密凭据。 */
    void authorizeAccess(Long userId, Long hostId);

    /** 加载主机并解密凭据，明文仅用于本次连接。 */
    Connection loadDecrypted(Long userId, Long hostId);
}
