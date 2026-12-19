package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record ConsentResponse(
        UUID id, String policyVersion, String purpose, String choice, Instant recordedAt) {}
