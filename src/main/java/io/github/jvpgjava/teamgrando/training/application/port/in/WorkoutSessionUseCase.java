package io.github.jvpgjava.teamgrando.training.application.port.in;

import io.github.jvpgjava.teamgrando.training.domain.model.LoadMode;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutCorrection;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSession;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSessionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface WorkoutSessionUseCase {

    SessionDetailView startSession(StartSessionCommand command);

    SessionPageResult listMySessions(ListMySessionsQuery query);

    SessionDetailView getMySession(UUID studentId, UUID sessionId);

    WorkoutSetRecord recordSet(RecordSetCommand command);

    WorkoutSetRecord updateSet(UpdateSetCommand command);

    void deleteSet(DeleteSetCommand command);

    SessionDetailView completeSession(CompleteSessionCommand command);

    SessionDetailView cancelSession(CancelSessionCommand command);

    CorrectionResult correctSession(CorrectSessionCommand command);

    SessionPageResult listStudentSessionsForCoach(ListStudentSessionsForCoachQuery query);

    record StartSessionCommand(
            UUID studentId,
            UUID assignmentId,
            UUID dayId,
            UUID clientId,
            Instant startedAt,
            String notes,
            UUID idempotencyKey,
            String traceId) {}

    record ListMySessionsQuery(
            UUID studentId,
            WorkoutSessionStatus status,
            Instant from,
            Instant to,
            String cursor,
            int limit) {}

    record ListStudentSessionsForCoachQuery(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID studentId,
            Instant from,
            Instant to,
            UUID exerciseId,
            boolean includeCanceled,
            String cursor,
            int limit) {}

    record RecordSetCommand(
            UUID studentId,
            UUID sessionId,
            UUID prescribedExerciseId,
            int ordinal,
            Integer reps,
            BigDecimal loadKg,
            LoadMode loadMode,
            Integer durationSeconds,
            BigDecimal rpe,
            boolean warmup,
            boolean skipped,
            String skipReason,
            String note,
            UUID clientId,
            UUID idempotencyKey,
            String traceId) {}

    record UpdateSetCommand(
            UUID studentId,
            UUID sessionId,
            UUID setId,
            Integer reps,
            boolean clearReps,
            BigDecimal loadKg,
            boolean clearLoadKg,
            LoadMode loadMode,
            Integer durationSeconds,
            boolean clearDurationSeconds,
            BigDecimal rpe,
            boolean clearRpe,
            Boolean warmup,
            Boolean skipped,
            String skipReason,
            String note,
            long expectedVersion,
            String traceId) {}

    record DeleteSetCommand(
            UUID studentId, UUID sessionId, UUID setId, long expectedVersion, String traceId) {}

    record CompleteSessionCommand(
            UUID studentId,
            UUID sessionId,
            Instant finishedAt,
            String notes,
            UUID idempotencyKey,
            String traceId) {}

    record CancelSessionCommand(
            UUID studentId, UUID sessionId, String reason, UUID idempotencyKey, String traceId) {}

    record SetCorrectionItem(
            UUID setId,
            Integer reps,
            boolean clearReps,
            BigDecimal loadKg,
            boolean clearLoadKg,
            LoadMode loadMode,
            Integer durationSeconds,
            boolean clearDurationSeconds,
            BigDecimal rpe,
            boolean clearRpe,
            Boolean warmup,
            Boolean skipped,
            String skipReason,
            String note,
            boolean deleteSet) {}

    record CorrectSessionCommand(
            UUID studentId,
            UUID sessionId,
            String reason,
            List<SetCorrectionItem> corrections,
            Long expectedVersion,
            UUID idempotencyKey,
            String traceId) {}

    record SessionDetailView(
            WorkoutSession session,
            List<WorkoutSetRecord> sets,
            List<WorkoutCorrection> corrections) {}

    record SessionSummaryView(WorkoutSession session, List<WorkoutSetRecord> sets) {}

    record SessionPageResult(List<SessionSummaryView> items, String nextCursor, boolean hasMore) {}

    record CorrectionResult(
            WorkoutSession session, WorkoutCorrection correction, List<WorkoutSetRecord> sets) {}
}
