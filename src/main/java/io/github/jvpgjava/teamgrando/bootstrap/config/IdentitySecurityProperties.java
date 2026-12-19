package io.github.jvpgjava.teamgrando.bootstrap.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.security")
public record IdentitySecurityProperties(
        Jwt jwt,
        Mfa mfa,
        Cookie cookie,
        Throttle throttle,
        @DefaultValue("24h") Duration invitationTtl,
        @DefaultValue("15m") Duration passwordResetTtl,
        BootstrapOwner bootstrapOwner,
        Policy policy) {

    public record Jwt(
            @DefaultValue("teamgrando-v1") String keyId,
            @DefaultValue("") String privateKeyPath,
            @DefaultValue("") String publicKeyPath,
            @DefaultValue("https://api.teamgrando.io") String issuer,
            @DefaultValue("teamgrando-api") String audience,
            @DefaultValue("10m") Duration accessTokenTtl,
            @DefaultValue("7d") Duration refreshInactivityTtl,
            @DefaultValue("30d") Duration refreshAbsoluteTtl,
            @DefaultValue("false") boolean allowEphemeralDevKeys) {}

    public record Mfa(
            @DefaultValue("Team Grando") String issuer,
            @DefaultValue("") String encryptionKeyBase64,
            @DefaultValue("false") boolean allowEphemeralDevKey,
            @DefaultValue("8") int recoveryCodeCount) {}

    public record Cookie(
            @DefaultValue("tg_refresh") String refreshName,
            @DefaultValue("XSRF-TOKEN") String csrfName,
            @DefaultValue("X-XSRF-TOKEN") String csrfHeaderName,
            @DefaultValue("/api/v1/auth") String path,
            @DefaultValue("true") boolean secure,
            @DefaultValue("Strict") String sameSite,
            @DefaultValue("https://teamgrando.io") List<String> allowedOrigins) {}

    public record Throttle(
            @DefaultValue("5") int loginMaxAttempts,
            @DefaultValue("15m") Duration loginWindow,
            @DefaultValue("3") int resetMaxAttempts,
            @DefaultValue("15m") Duration resetWindow) {}

    public record BootstrapOwner(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("") String email,
            @DefaultValue("") String displayName,
            @DefaultValue("") String password) {}

    public record Policy(
            @DefaultValue("true") boolean pilotAdultOnly,
            @DefaultValue("false") boolean healthDataEnabled,
            @DefaultValue("2026-12-v1") String termsPolicyVersion,
            @DefaultValue("2026-12-v1") String privacyPolicyVersion) {}
}
