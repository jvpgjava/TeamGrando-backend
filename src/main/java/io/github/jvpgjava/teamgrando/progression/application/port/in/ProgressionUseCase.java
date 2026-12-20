package io.github.jvpgjava.teamgrando.progression.application.port.in;

import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ProgressionUseCase {

    ProgressionOverview getMyProgression(MyProgressionQuery query);

    ProgressionOverview getStudentProgressionForCoach(CoachProgressionQuery query);

    boolean rebuildForEvent(RebuildEventCommand command);

    record MyProgressionQuery(UUID studentId, UUID exerciseId, LocalDate from, LocalDate to) {}

    record CoachProgressionQuery(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID studentId,
            UUID exerciseId,
            LocalDate from,
            LocalDate to) {}

    record RebuildEventCommand(UUID studentId, UUID sessionId, UUID sourceEventId, String reason) {}

    record ProgressionOverview(
            UUID studentId,
            LocalDate from,
            LocalDate to,
            List<ExerciseProgressionReport> exercises) {}
}
