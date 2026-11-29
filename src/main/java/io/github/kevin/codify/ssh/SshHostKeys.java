package io.github.kevin.codify.ssh;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;

/** SSH 主机地址与 SHA256 指纹的统一格式化工具。 */
public final class SshHostKeys {

    private static final String SHA256_PREFIX = "SHA256:";

    private SshHostKeys() {}

    /** JSch 传入仓库的主机键：默认端口为 host，非默认端口为 [host]:port。 */
    public static Address parseRepositoryHost(String repositoryHost) {
        if (repositoryHost == null || repositoryHost.isBlank()) {
            throw invalidHost(repositoryHost);
        }
        String value = repositoryHost.trim();
        if (value.startsWith("[")) {
            int closing = value.indexOf(']');
            if (closing <= 1 || closing + 2 >= value.length()
                    || value.charAt(closing + 1) != ':') {
                throw invalidHost(repositoryHost);
            }
            String host = normalizeHost(value.substring(1, closing));
            int port = parsePort(value.substring(closing + 2));
            return new Address(host, port);
        }

        int firstColon = value.indexOf(':');
        int lastColon = value.lastIndexOf(':');
        if (firstColon >= 0 && firstColon == lastColon) {
            // 同时兼容调用方显式传入 host:port；JSch 自身使用 [host]:port。
            return new Address(normalizeHost(value.substring(0, firstColon)),
                    parsePort(value.substring(firstColon + 1)));
        }
        // 默认端口 IPv6 字面量含多个冒号，不能再按 host:port 拆分。
        return new Address(normalizeHost(value), 22);
    }

    /** 将管理端提交的 host/port 规范化；host 字段不接受端口或方括号。 */
    public static Address address(String host, int port) {
        return new Address(normalizeHost(host), validatePort(port));
    }

    public static String normalizeHost(String host) {
        if (host == null || host.isBlank()) {
            throw invalidHost(host);
        }
        String value = host.trim();
        if (value.endsWith(".")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value.isEmpty() || value.length() > 253
                || value.indexOf('[') >= 0 || value.indexOf(']') >= 0
                || value.indexOf('@') >= 0 || value.indexOf('/') >= 0
                || value.indexOf('\\') >= 0) {
            throw invalidHost(host);
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                throw invalidHost(host);
            }
        }

        if (value.indexOf(':') >= 0) {
            if (!value.matches("[0-9A-Fa-f:.]+")) {
                throw invalidHost(host);
            }
            try {
                InetAddress parsed = InetAddress.getByName(value);
                if (!(parsed instanceof Inet6Address)) {
                    throw invalidHost(host);
                }
                return parsed.getHostAddress().toLowerCase(Locale.ROOT);
            } catch (UnknownHostException e) {
                throw invalidHost(host);
            }
        }

        String lower = value.toLowerCase(Locale.ROOT);
        if (!lower.matches("[a-z0-9_](?:[a-z0-9_.-]*[a-z0-9_])?")) {
            throw invalidHost(host);
        }
        for (String label : lower.split("\\.", -1)) {
            if (label.isEmpty() || label.length() > 63 || label.startsWith("-") || label.endsWith("-")) {
                throw invalidHost(host);
            }
        }
        return lower;
    }

    public static int validatePort(int port) {
        if (port < 1 || port > 65535) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "SSH 端口必须在 1..65535 之间");
        }
        return port;
    }

    private static int parsePort(String value) {
        try {
            return validatePort(Integer.parseInt(value));
        } catch (NumberFormatException e) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "SSH 主机密钥仓库地址端口不合法: " + value);
        }
    }

    /** OpenSSH 兼容指纹：SHA256:Base64(SHA-256(raw public key blob)，无填充)。 */
    public static String sha256(byte[] keyBlob) {
        if (keyBlob == null || keyBlob.length == 0) {
            throw new IllegalArgumentException("主机密钥不能为空");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(keyBlob);
            return SHA256_PREFIX + Base64.getEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", e);
        }
    }

    public static boolean isSha256Fingerprint(String value) {
        return value != null && value.matches("SHA256:[A-Za-z0-9+/]{43}");
    }

    public static String unknownHostMessage(Address address, byte[] observedKey) {
        return "SSH 主机密钥未登记，已拒绝连接：host=" + address.host()
                + ", port=" + address.port() + ", observed " + sha256(observedKey)
                + "。请管理员从受信任渠道核对服务端指纹后显式登记。";
    }

    public static String changedHostMessage(
            Address address, byte[] observedKey, String registeredFingerprint) {
        return "SSH 主机密钥已变化，已拒绝连接：host=" + address.host()
                + ", port=" + address.port() + ", observed " + sha256(observedKey)
                + ", registered " + registeredFingerprint
                + "。请联系管理员核对并更新已登记指纹。";
    }

    private static BusinessException invalidHost(String host) {
        return new BusinessException(ApiCode.VALIDATION_ERROR, "SSH 主机地址不合法: " + host);
    }

    /** 规范化主机地址；host 与 port 共同构成唯一信任键。 */
    public record Address(String host, int port) {
        public Address {
            host = normalizeHost(host);
            validatePort(port);
        }

        public String repositoryHost() {
            return port == 22 ? host : "[" + host + "]:" + port;
        }
    }
}
