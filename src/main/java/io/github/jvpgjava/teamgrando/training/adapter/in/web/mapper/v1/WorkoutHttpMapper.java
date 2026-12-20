package io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.SetCorrectionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutCorrectionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSessionPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSessionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSetResponse;
import io.github.jvpgjava.teamgrando.training.application.port.in.WorkoutSessionUseCase;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutCorrection;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSession;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class WorkoutHttpMapper {

    public WorkoutSetResponse toSetResponse(WorkoutSetRecord s) {
        return new WorkoutSetResponse(
                s.id(),
                s.sessionId(),
                s.prescribedExerciseId(),
                s.exerciseId(),
                s.ordinal(),
                s.reps(),
                s.loadKg(),
                s.normalizedTotalLoadKg(),
                s.loadMode().name(),
                s.durationSeconds(),
                s.rpe(),
                s.warmup(),
                s.skipped(),
                s.skipReason(),
                s.note(),
                s.clientId(),
                s.createdAt(),
                s.updatedAt(),
                s.version());
    }

    public WorkoutCorrectionResponse toCorrectionResponse(WorkoutCorrection c) {
        return new WorkoutCorrectionResponse(
                c.id(),
                c.sessionId(),
                c.actorAccountId(),
                c.revision(),
                c.reason(),
                c.changesJson(),
                c.createdAt());
    }

    public WorkoutSessionResponse toSessionResponse(WorkoutSessionUseCase.SessionDetailView view) {
        return mapSession(view.session(), view.sets(), view.corrections());
    }

    public WorkoutSessionPageResponse toSessionPageResponse(
            WorkoutSessionUseCase.SessionPageResult page) {
        List<WorkoutSessionResponse> items =
                page.items().stream()
                        .map(item -> mapSession(item.session(), item.sets(), List.of()))
                        .toList();
        return new WorkoutSessionPageResponse(items, page.nextCursor(), page.hasMore());
    }

    public List<WorkoutSessionUseCase.SetCorrectionItem> toCorrectionItems(
            List<SetCorrectionRequest> requests) {
        return requests.stream()
                .map(r ->
                        new WorkoutSessionUseCase.SetCorrectionItem(
                                r.setId(),
                                r.reps(),
                                Boolean.TRUE.equals(r.clearReps()),
                                r.loadKg(),
                                Boolean.TRUE.equals(r.clearLoadKg()),
                                r.loadMode(),
                                r.durationSeconds(),
                                Boolean.TRUE.equals(r.clearDurationSeconds()),
                                r.rpe(),
                                Boolean.TRUE.equals(r.clearRpe()),
                                r.warmup(),
                                r.skipped(),
                                r.skipReason(),
                                r.note(),
                                Boolean.TRUE.equals(r.deleteSet())))
                .toList();
    }

    private WorkoutSessionResponse mapSession(
            WorkoutSession s, List<WorkoutSetRecord> sets, List<WorkoutCorrection> corrections) {
        return new WorkoutSessionResponse(
                s.id(),
                s.studentId(),
                s.assignmentId(),
                s.planVersionId(),
                s.planDayId(),
                s.status().name(),
                s.startedAt(),
                s.finishedAt(),
                s.clientId(),
                s.cancelReason(),
                s.notes(),
                s.revision(),
                s.createdAt(),
                s.updatedAt(),
                s.version(),
                sets.stream().map(this::toSetResponse).toList(),
                corrections.stream().map(this::toCorrectionResponse).toList());
    }
}
