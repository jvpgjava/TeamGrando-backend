package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record CoachAssignmentResponse(
        UUID id,
        UUID coachId,
        UUID studentId,
        Instant validFrom,
        Instant validTo,
        Instant revokedAt) {}
