package io.github.kevin.codify.security;

import io.github.kevin.codify.config.EncryptProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * 凭据加解密服务。
 *
 * <p>算法：AES-256-GCM（NoPadding）。密钥来自 {@link EncryptProperties} 中 Base64 编码的
 * 32 字节密钥，绝不硬编码。加密结果格式为 {@code Base64(IV(12字节) + 密文)}，解密时还原明文。
 */
@Service
public class CryptoService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String ALGORITHM = "AES";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;

    private final SecretKeySpec secretKey;
    private final List<SecretKeySpec> legacySecretKeys;
    private final SecureRandom secureRandom = new SecureRandom();

    public CryptoService(EncryptProperties encryptProperties) {
        this.secretKey = parseKey(encryptProperties.getAesKey(), "AES");
        this.legacySecretKeys = new ArrayList<>();
        String legacy = encryptProperties.getLegacyAesKey();
        if (legacy != null && !legacy.isBlank()) {
            SecretKeySpec legacyKey = parseKey(legacy, "旧 AES");
            if (!java.util.Arrays.equals(secretKey.getEncoded(), legacyKey.getEncoded())) {
                legacySecretKeys.add(legacyKey);
            }
        }
    }

    private static SecretKeySpec parseKey(String encoded, String label) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException(label + " 密钥未配置");
        }
        try {
            byte[] keyBytes = Base64.getDecoder().decode(encoded);
            if (keyBytes.length != 32) {
                throw new IllegalStateException(label + " 密钥必须为 32 字节（Base64 编码）");
            }
            return new SecretKeySpec(keyBytes, ALGORITHM);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(label + " 密钥不是合法 Base64", e);
        }
    }

    /**
     * 加密明文。
     *
     * @param plainText 明文（可为 null，返回 null）
     * @return Base64(IV + 密文)
     */
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            byte[] out = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(cipherText, 0, out, iv.length, cipherText.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("加密失败", e);
        }
    }

    /**
     * 解密密文。
     *
     * @param cipherTextBase64 Base64(IV + 密文)（可为 null / 空，返回 null）
     * @return 明文
     */
    public String decrypt(String cipherTextBase64) {
        if (cipherTextBase64 == null || cipherTextBase64.isEmpty()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(cipherTextBase64);
            if (decoded.length <= IV_LENGTH) {
                throw new IllegalStateException("解密失败");
            }

            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(decoded, 0, iv, 0, IV_LENGTH);

            byte[] cipherText = new byte[decoded.length - IV_LENGTH];
            System.arraycopy(decoded, IV_LENGTH, cipherText, 0, cipherText.length);

            GeneralSecurityException lastFailure = null;
            List<SecretKeySpec> candidates = new ArrayList<>(legacySecretKeys.size() + 1);
            candidates.add(secretKey);
            candidates.addAll(legacySecretKeys);
            for (SecretKeySpec key : candidates) {
                try {
                    Cipher cipher = Cipher.getInstance(TRANSFORMATION);
                    cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
                    byte[] plain = cipher.doFinal(cipherText);
                    return new String(plain, StandardCharsets.UTF_8);
                } catch (GeneralSecurityException e) {
                    lastFailure = e;
                }
            }
            throw new IllegalStateException("解密失败", lastFailure);
        } catch (Exception e) {
            if (e instanceof IllegalStateException stateException) {
                throw stateException;
            }
            throw new IllegalStateException("解密失败", e);
        }
    }
}
