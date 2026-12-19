package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthTokensResponse(
        UUID accountId,
        UUID sessionId,
        String tokenType,
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        Instant refreshTokenExpiresAt,
        Set<String> roles,
        boolean mfaEnrollmentRequired) {}
