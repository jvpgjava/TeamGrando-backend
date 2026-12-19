package io.github.jvpgjava.teamgrando.identity.application.port.out;

public interface TokenCryptoPort {

    String generateOpaqueToken();

    String sha256Hex(String rawValue);

    String generateTotpSecretBase32();

    String encryptSecret(String plainText);

    String decryptSecret(String cipherText);

    String generateRecoveryCode();
}
