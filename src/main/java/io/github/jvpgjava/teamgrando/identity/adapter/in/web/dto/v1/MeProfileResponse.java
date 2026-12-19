package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.util.Set;
import java.util.UUID;

public record MeProfileResponse(
        UUID id,
        String email,
        String displayName,
        String status,
        String locale,
        String timezone,
        boolean ageVerified,
        boolean mfaRequired,
        boolean mfaEnabled,
        Set<String> roles,
        long version) {}
