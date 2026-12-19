package io.github.jvpgjava.teamgrando.identity.adapter.out.security;

import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class AesGcmTokenCryptoAdapter implements TokenCryptoPort {

    private static final String CIPHER_PREFIX = "v1:";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final SecureRandom secureRandom = new SecureRandom();
    private final SecretKey encryptionKey;

    public AesGcmTokenCryptoAdapter(String keyBase64, boolean allowEphemeralDevKey) {
        if (keyBase64 != null && !keyBase64.isBlank()) {
            byte[] decoded = Base64.getDecoder().decode(keyBase64.trim());
            if (decoded.length != 32) {
                throw new IllegalStateException(
                        "MFA encryption key must decode to exactly 32 bytes (AES-256).");
            }
            this.encryptionKey = new SecretKeySpec(decoded, "AES");
        } else if (allowEphemeralDevKey) {
            byte[] ephemeral = new byte[32];
            secureRandom.nextBytes(ephemeral);
            this.encryptionKey = new SecretKeySpec(ephemeral, "AES");
        } else {
            throw new IllegalStateException(
                    "MFA_ENCRYPTION_KEY_BASE64 is required when ephemeral dev keys are disabled.");
        }
    }

    @Override
    public String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Override
    public String sha256Hex(String rawValue) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawValue.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    @Override
    public String generateTotpSecretBase32() {
        byte[] bytes = new byte[20];
        secureRandom.nextBytes(bytes);
        return TotpGenerator.encodeBase32(bytes);
    }

    @Override
    public String encryptSecret(String plainText) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherText, 0, combined, iv.length, cipherText.length);
            return CIPHER_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt MFA secret", ex);
        }
    }

    @Override
    public String decryptSecret(String cipherText) {
        if (cipherText == null || !cipherText.startsWith(CIPHER_PREFIX)) {
            throw new IllegalStateException("Unsupported MFA secret envelope");
        }
        try {
            byte[] combined =
                    Base64.getDecoder().decode(cipherText.substring(CIPHER_PREFIX.length()));
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] payload = new byte[combined.length - GCM_IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(combined, GCM_IV_LENGTH, payload, 0, payload.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(payload), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to decrypt MFA secret", ex);
        }
    }

    @Override
    public String generateRecoveryCode() {
        StringBuilder code = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                code.append('-');
            }
            code.append(RECOVERY_ALPHABET.charAt(secureRandom.nextInt(RECOVERY_ALPHABET.length())));
        }
        return code.toString();
    }
}
