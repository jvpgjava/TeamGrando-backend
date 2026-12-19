package io.github.jvpgjava.teamgrando.common.security;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedPrincipal(
        UUID accountId, UUID sessionId, Set<String> roles, boolean mfaEnrollmentRequired) {}
