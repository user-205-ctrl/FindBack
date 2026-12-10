package com.findback.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

/** 生成或校验账号密码的加盐 PBKDF2 凭据。 */
public final class PasswordUtil {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    /** 调用者可在使用后清除传入的 char 数组。 */
    public static PasswordHash hash(char[] password) {
        Objects.requireNonNull(password);
        if (password.length == 0) {
            throw new IllegalArgumentException("密码不能为空");
        }

        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        Base64.Encoder encoder = Base64.getEncoder();
        return new PasswordHash(encoder.encodeToString(deriveKey(password, salt)), encoder.encodeToString(salt));
    }

    public static boolean verify(char[] password, String storedHash, String storedSalt) {
        Objects.requireNonNull(password);
        if (password.length == 0 || storedHash == null || storedSalt == null) {
            return false;
        }

        byte[] expected;
        byte[] salt;
        try {
            Base64.Decoder decoder = Base64.getDecoder();
            expected = decoder.decode(storedHash);
            salt = decoder.decode(storedSalt);
        } catch (IllegalArgumentException exception) {
            return false;
        }
        if (expected.length != HASH_BYTES || salt.length != SALT_BYTES) {
            return false;
        }

        return MessageDigest.isEqual(expected, deriveKey(password, salt));
    }

    private static byte[] deriveKey(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, HASH_BYTES * Byte.SIZE);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法使用 PBKDF2 处理密码", exception);
        } finally {
            // PBEKeySpec 保存了密码数组的副本，计算完成后清理。
            spec.clearPassword();
        }
    }

    public record PasswordHash(String hash, String salt) {
        @Override
        public String toString() {
            return "PasswordHash";
        }
    }
}
