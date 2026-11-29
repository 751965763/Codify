package io.github.kevin.codify.ssh;

import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.JSchChangedHostKeyException;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.JSchUnknownHostKeyException;
import com.jcraft.jsch.Session;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.util.Base64;

/** 将 JSch 主机密钥异常转换为包含 host/port 与观测指纹的安全错误。 */
public final class SshHostKeyErrors {

    private SshHostKeyErrors() {}

    public static BusinessException fromJSch(
            JSchException error, Session session, String host, int port) {
        if (error instanceof JSchUnknownHostKeyException) {
            return new BusinessException(ApiCode.FORBIDDEN,
                    unknownMessage(host, port, session));
        }
        if (error instanceof JSchChangedHostKeyException) {
            HostKey observed = session == null ? null : session.getHostKey();
            String fingerprint = observed == null
                    ? "unavailable" : SshHostKeys.sha256(keyBlob(observed));
            return new BusinessException(ApiCode.FORBIDDEN,
                    "SSH 主机密钥已变化，已拒绝连接：host=" + host + ", port=" + port
                            + ", observed " + fingerprint
                            + "。请联系管理员核对并更新已登记指纹。");
        }
        return new BusinessException(ApiCode.INTERNAL, "SSH 连接失败: " + error.getMessage());
    }

    private static String unknownMessage(String host, int port, Session session) {
        HostKey observed = session == null ? null : session.getHostKey();
        if (observed != null) {
            return SshHostKeys.unknownHostMessage(
                    SshHostKeys.address(host, port), keyBlob(observed));
        }
        return "SSH 主机密钥未登记，已拒绝连接：host=" + host + ", port=" + port
                + ", observed SHA256=unavailable。请联系管理员核对服务端指纹。";
    }

    private static byte[] keyBlob(HostKey hostKey) {
        return Base64.getDecoder().decode(hostKey.getKey());
    }
}
