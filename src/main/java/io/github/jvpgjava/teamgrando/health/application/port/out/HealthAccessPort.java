package io.github.jvpgjava.teamgrando.health.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface HealthAccessPort {

    boolean hasActiveHealthDataSharingConsent(UUID studentId);

    boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now);

    boolean studentExists(UUID studentId);

    Optional<String> findAccountTimezone(UUID accountId);
}
