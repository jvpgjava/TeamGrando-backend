package io.github.jvpgjava.teamgrando.identity.domain.model;

import java.time.Instant;
import java.util.UUID;

public record ConsentRecord(
        UUID id,
        UUID accountId,
        String policyVersion,
        ConsentPurpose purpose,
        ConsentChoice choice,
        Instant recordedAt) {}
