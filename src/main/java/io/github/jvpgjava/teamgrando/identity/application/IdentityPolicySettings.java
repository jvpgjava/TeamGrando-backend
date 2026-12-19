package io.github.jvpgjava.teamgrando.identity.application;

import java.time.Duration;

public record IdentityPolicySettings(
        Duration accessTokenTtl,
        Duration refreshInactivityTtl,
        Duration refreshAbsoluteTtl,
        Duration invitationTtl,
        Duration passwordResetTtl,
        int loginMaxAttempts,
        Duration loginWindow,
        int resetMaxAttempts,
        Duration resetWindow,
        int recoveryCodeCount,
        String mfaIssuer,
        boolean pilotAdultOnly,
        boolean healthDataEnabled,
        String termsPolicyVersion,
        String privacyPolicyVersion) {}
