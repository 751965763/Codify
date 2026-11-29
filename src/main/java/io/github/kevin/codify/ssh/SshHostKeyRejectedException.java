package io.github.kevin.codify.ssh;

import io.github.kevin.codify.common.BusinessException;

/** 主机密钥校验失败；连接路径不得捕获后降级为自动信任。 */
public class SshHostKeyRejectedException extends BusinessException {

    public SshHostKeyRejectedException(String message) {
        super(40301, message);
    }
}
