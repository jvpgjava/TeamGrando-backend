package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record InvitationResponse(UUID invitationId, UUID accountId, Instant expiresAt) {}
