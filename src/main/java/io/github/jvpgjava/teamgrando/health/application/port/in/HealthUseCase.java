package io.github.jvpgjava.teamgrando.health.application.port.in;

import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import io.github.jvpgjava.teamgrando.health.domain.model.GoalReflection;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalKind;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalStatus;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthShareableField;
import io.github.jvpgjava.teamgrando.health.domain.model.MeasurementSource;
import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface HealthUseCase {

    MeasurementPageResult listMyMeasurements(ListMeasurementsQuery query);

    BodyMeasurement createMeasurement(CreateMeasurementCommand command);

    BodyMeasurement updateMeasurement(UpdateMeasurementCommand command);

    void deleteMeasurement(DeleteMeasurementCommand command);

    List<GoalProgressView> listMyGoals(UUID studentId);

    PrivateHealthGoal createGoal(CreateGoalCommand command);

    PrivateHealthGoal updateGoal(UpdateGoalCommand command);

    GoalReflection recordGoalReflection(RecordGoalReflectionCommand command);

    SharedHealthSummaryView getSharedHealthSummary(SharedHealthSummaryQuery query);

    record Actor(UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {}

    record ListMeasurementsQuery(
            UUID studentId, LocalDate fromDate, LocalDate toDate, String cursor, int limit) {}

    record MeasurementPageResult(List<BodyMeasurement> items, String nextCursor, boolean hasMore) {}

    record CreateMeasurementCommand(
            UUID studentId,
            Instant takenAt,
            String timezone,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPct,
            BigDecimal leanMassKg,
            BigDecimal waistCm,
            String method,
            MeasurementSource source,
            Set<HealthShareableField> sharedFields,
            String note,
            String traceId) {}

    record UpdateMeasurementCommand(
            UUID studentId,
            UUID measurementId,
            Instant takenAt,
            BigDecimal weightKg,
            boolean clearWeightKg,
            BigDecimal heightCm,
            boolean clearHeightCm,
            BigDecimal bodyFatPct,
            boolean clearBodyFatPct,
            BigDecimal leanMassKg,
            boolean clearLeanMassKg,
            BigDecimal waistCm,
            boolean clearWaistCm,
            String method,
            MeasurementSource source,
            Set<HealthShareableField> sharedFields,
            String note,
            boolean clearNote,
            long expectedVersion,
            String traceId) {}

    record DeleteMeasurementCommand(
            UUID studentId, UUID measurementId, long expectedVersion, String traceId) {}

    record GoalProgressView(
            PrivateHealthGoal goal,
            BigDecimal latestMeasuredValue,
            LocalDate latestMeasurementDate,
            long reflectionCount,
            LocalDate lastReflectionDate) {}

    record CreateGoalCommand(
            UUID studentId,
            HealthGoalKind kind,
            String title,
            BigDecimal privateTargetValue,
            String unit,
            LocalDate startDate,
            LocalDate targetDate,
            String note,
            String traceId) {}

    record UpdateGoalCommand(
            UUID studentId,
            UUID goalId,
            String title,
            BigDecimal privateTargetValue,
            boolean clearTargetValue,
            String unit,
            HealthGoalStatus status,
            LocalDate targetDate,
            boolean clearTargetDate,
            String note,
            boolean clearNote,
            long expectedVersion,
            String traceId) {}

    record RecordGoalReflectionCommand(
            UUID studentId,
            UUID goalId,
            LocalDate reflectionDate,
            String note,
            String moodTag,
            boolean requestNeutralCredit,
            UUID idempotencyKey,
            String traceId) {}

    record SharedHealthSummaryQuery(
            Actor actor, UUID studentId, LocalDate fromDate, LocalDate toDate, String traceId) {}

    record SharedMeasurementPoint(
            UUID measurementId,
            LocalDate localDate,
            Instant takenAt,
            String method,
            MeasurementSource source,
            Set<HealthShareableField> sharedFields,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPct,
            BigDecimal leanMassKg,
            BigDecimal waistCm) {}

    record SharedHealthSummaryView(
            UUID studentId,
            LocalDate fromDate,
            LocalDate toDate,
            int sampleCount,
            Set<HealthShareableField> authorizedFieldsPresent,
            List<SharedMeasurementPoint> points) {}
}
