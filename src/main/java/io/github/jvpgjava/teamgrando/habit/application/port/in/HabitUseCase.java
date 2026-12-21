package io.github.jvpgjava.teamgrando.habit.application.port.in;

import io.github.jvpgjava.teamgrando.habit.domain.model.AppealStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitAppeal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitCheckin;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitFrequency;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoalStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitReview;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitTemplate;
import io.github.jvpgjava.teamgrando.habit.domain.model.ProofPolicy;
import io.github.jvpgjava.teamgrando.habit.domain.model.ReviewDecision;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface HabitUseCase {

    List<HabitTemplate> listTemplates();

    HabitTemplate createTemplate(CreateTemplateCommand command);

    List<HabitGoal> listMyHabits(UUID studentId);

    HabitGoal createMyHabit(CreateHabitCommand command);

    HabitGoal updateMyHabit(UpdateHabitCommand command);

    HabitCheckin submitCheckin(SubmitCheckinCommand command);

    CheckinPageResult listMyCheckins(ListMyCheckinsQuery query);

    CheckinPageResult listReviewQueue(ListReviewQueueQuery query);

    ReviewResult reviewCheckin(ReviewCheckinCommand command);

    HabitAppeal openAppeal(OpenAppealCommand command);

    ResolveAppealResult resolveAppeal(ResolveAppealCommand command);

    record Actor(UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {}

    record CreateTemplateCommand(
            Actor actor,
            String code,
            String title,
            String description,
            HabitFrequency frequency,
            ProofPolicy proofPolicy,
            String accessibleAlternative,
            boolean autoApprove,
            String traceId) {}

    record CreateHabitCommand(
            UUID studentId,
            UUID templateId,
            String title,
            String timezone,
            LocalDate startDate,
            LocalDate endDate,
            String traceId) {}

    record UpdateHabitCommand(
            UUID studentId,
            UUID habitId,
            String title,
            String timezone,
            HabitGoalStatus status,
            LocalDate endDate,
            boolean clearEndDate,
            long expectedVersion,
            String traceId) {}

    record SubmitCheckinCommand(
            UUID studentId,
            UUID goalId,
            LocalDate localDate,
            UUID assetId,
            boolean usedAccessibleAlternative,
            String note,
            UUID idempotencyKey,
            String traceId) {}

    record ListMyCheckinsQuery(UUID studentId, UUID goalId, String cursor, int limit) {}

    record ListReviewQueueQuery(Actor actor, CheckinStatus status, String cursor, int limit) {}

    record CheckinPageResult(List<HabitCheckin> items, String nextCursor, boolean hasMore) {}

    record ReviewCheckinCommand(
            Actor actor,
            UUID checkinId,
            ReviewDecision decision,
            String reason,
            UUID idempotencyKey,
            String traceId) {}

    record ReviewResult(HabitCheckin checkin, HabitReview review) {}

    record OpenAppealCommand(
            UUID studentId, UUID checkinId, String reason, UUID idempotencyKey, String traceId) {}

    record ResolveAppealCommand(
            Actor actor,
            UUID appealId,
            AppealStatus decision,
            String resolutionReason,
            UUID idempotencyKey,
            String traceId) {}

    record ResolveAppealResult(HabitAppeal appeal, HabitCheckin checkin) {}
}
