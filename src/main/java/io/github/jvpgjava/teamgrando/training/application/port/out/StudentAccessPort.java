package io.github.jvpgjava.teamgrando.training.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface StudentAccessPort {

    boolean isActiveStudent(UUID accountId);

    boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now);
}
