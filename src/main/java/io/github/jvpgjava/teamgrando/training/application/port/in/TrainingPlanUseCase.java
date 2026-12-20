package io.github.jvpgjava.teamgrando.training.application.port.in;

import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingPlan;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface TrainingPlanUseCase {

    PlanPageResult listPlans(ListPlansQuery query);

    PlanSummaryResult createPlan(CreatePlanCommand command);

    PlanVersionView getDraft(GetDraftQuery query);

    PlanVersionView updateDraft(UpdateDraftCommand command);

    PlanVersionView publishPlan(PublishPlanCommand command);

    record ListPlansQuery(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID filterCoachId,
            String cursor,
            int limit) {}

    record PlanSummaryResult(
            TrainingPlan plan, UUID draftVersionId, Integer latestPublishedVersionNumber) {}

    record PlanPageResult(List<PlanSummaryResult> items, String nextCursor, boolean hasMore) {}

    record CreatePlanCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            String title,
            String description,
            String traceId) {}

    record GetDraftQuery(
            UUID actorId, Set<String> actorRoles, boolean mfaEnrollmentRequired, UUID planId) {}

    record UpdateDraftCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID planId,
            String title,
            String description,
            List<DayInput> days,
            long expectedVersion,
            String traceId) {}

    record DayInput(
            int ordinal, String name, String notes, List<PrescribedExerciseInput> exercises) {}

    record PrescribedExerciseInput(
            UUID exerciseId,
            int ordinal,
            int targetSets,
            Integer repMin,
            Integer repMax,
            Integer durationSeconds,
            Integer restSeconds,
            String loadHint,
            String notes) {}

    record PublishPlanCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID planId,
            UUID idempotencyKey,
            String traceId) {}

    record PlanVersionView(
            TrainingPlan plan, PlanVersion planVersion, Map<UUID, Exercise> exercisesById) {}
}
