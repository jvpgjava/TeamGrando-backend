package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CoachAssignmentRepository {

    Optional<CoachAssignment> findById(UUID id);

    Optional<CoachAssignment> findActiveByCoachAndStudent(
            UUID coachId, UUID studentId, Instant now);

    boolean hasActiveAssignment(UUID coachId, UUID studentId, Instant now);

    CoachAssignment save(CoachAssignment assignment);
}
