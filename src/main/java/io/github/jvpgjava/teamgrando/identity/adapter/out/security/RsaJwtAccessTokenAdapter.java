package io.github.jvpgjava.teamgrando.identity.adapter.out.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccessTokenPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

public class RsaJwtAccessTokenAdapter implements AccessTokenPort {

    private final String keyId;
    private final String issuer;
    private final String audience;
    private final Duration accessTokenTtl;
    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;
    private final TimeProvider timeProvider;

    public RsaJwtAccessTokenAdapter(
            String keyId,
            String privateKeyPath,
            String publicKeyPath,
            String issuer,
            String audience,
            Duration accessTokenTtl,
            boolean allowEphemeralDevKeys,
            TimeProvider timeProvider) {
        this.keyId = keyId;
        this.issuer = issuer;
        this.audience = audience;
        this.accessTokenTtl = accessTokenTtl;
        this.timeProvider = timeProvider;

        boolean hasPaths =
                privateKeyPath != null
                        && !privateKeyPath.isBlank()
                        && publicKeyPath != null
                        && !publicKeyPath.isBlank();
        if (hasPaths) {
            this.privateKey = loadPrivateKey(Path.of(privateKeyPath));
            this.publicKey = loadPublicKey(Path.of(publicKeyPath));
        } else if (allowEphemeralDevKeys) {
            KeyPair keyPair = generateEphemeralRsaKeyPair();
            this.privateKey = (RSAPrivateKey) keyPair.getPrivate();
            this.publicKey = (RSAPublicKey) keyPair.getPublic();
        } else {
            throw new IllegalStateException(
                    "JWT_PRIVATE_KEY_PATH and JWT_PUBLIC_KEY_PATH are required when ephemeral dev"
                            + " keys are disabled.");
        }
    }

    @Override
    public IssuedAccessToken issue(Account account, UUID sessionId, Instant now) {
        Instant expiresAt = now.plus(accessTokenTtl);
        String jti = UUID.randomUUID().toString();
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuer)
                        .audience(audience)
                        .subject(account.id().toString())
                        .jwtID(jti)
                        .issueTime(Date.from(now))
                        .notBeforeTime(Date.from(now))
                        .expirationTime(Date.from(expiresAt))
                        .claim("sid", sessionId.toString())
                        .claim("roles", account.roles().stream().map(Role::name).sorted().toList())
                        .build();

        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(keyId).build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(new RSASSASigner(privateKey));
            return new IssuedAccessToken(jwt.serialize(), expiresAt, jti);
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign RS256 access token", ex);
        }
    }

    public Optional<VerifiedAccessToken> verify(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(rawToken);
            if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())
                    || !keyId.equals(jwt.getHeader().getKeyID())) {
                return Optional.empty();
            }
            if (!jwt.verify(new RSASSAVerifier(publicKey))) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Instant now = timeProvider.now();
            if (!issuer.equals(claims.getIssuer())
                    || claims.getAudience() == null
                    || !claims.getAudience().contains(audience)) {
                return Optional.empty();
            }
            if (claims.getExpirationTime() == null
                    || !now.isBefore(claims.getExpirationTime().toInstant())) {
                return Optional.empty();
            }
            if (claims.getNotBeforeTime() != null
                    && now.isBefore(claims.getNotBeforeTime().toInstant().minusSeconds(5))) {
                return Optional.empty();
            }
            if (claims.getSubject() == null
                    || claims.getJWTID() == null
                    || claims.getStringClaim("sid") == null) {
                return Optional.empty();
            }
            return Optional.of(
                    new VerifiedAccessToken(
                            UUID.fromString(claims.getSubject()),
                            UUID.fromString(claims.getStringClaim("sid")),
                            claims.getJWTID()));
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public record VerifiedAccessToken(UUID accountId, UUID sessionId, String jti) {}

    private static RSAPrivateKey loadPrivateKey(Path path) {
        try {
            String pem = Files.readString(path);
            String body =
                    pem.replaceAll("-----BEGIN [A-Z ]+-----", "")
                            .replaceAll("-----END [A-Z ]+-----", "")
                            .replaceAll("\\s+", "");
            byte[] der = Base64.getDecoder().decode(body);
            return (RSAPrivateKey)
                    KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (IOException | GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to load RSA private key PEM from " + path, ex);
        }
    }

    private static RSAPublicKey loadPublicKey(Path path) {
        try {
            String pem = Files.readString(path);
            String body =
                    pem.replaceAll("-----BEGIN [A-Z ]+-----", "")
                            .replaceAll("-----END [A-Z ]+-----", "")
                            .replaceAll("\\s+", "");
            byte[] der = Base64.getDecoder().decode(body);
            return (RSAPublicKey)
                    KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (IOException | GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to load RSA public key PEM from " + path, ex);
        }
    }

    private static KeyPair generateEphemeralRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to generate ephemeral RSA key pair", ex);
        }
    }
}
