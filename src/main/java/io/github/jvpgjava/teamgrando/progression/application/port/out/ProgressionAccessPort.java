package io.github.jvpgjava.teamgrando.progression.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface ProgressionAccessPort {

    boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now);
}
