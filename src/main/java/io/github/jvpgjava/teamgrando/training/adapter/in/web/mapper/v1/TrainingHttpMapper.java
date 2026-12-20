package io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.ExercisePageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.ExerciseResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanDayRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanDayResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanSummaryResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanVersionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PrescribedExerciseResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.TrainingAssignmentPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.TrainingAssignmentResponse;
import io.github.jvpgjava.teamgrando.training.application.port.in.ExerciseCatalogUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingAssignmentUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingPlanUseCase;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class TrainingHttpMapper {

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new TrainingException(
                    ErrorCode.PRECONDITION_REQUIRED,
                    "Cabeçalho If-Match é obrigatório para esta atualização.");
        }
        String cleaned = ifMatchHeader.trim();
        if (cleaned.startsWith("W/")) {
            cleaned = cleaned.substring(2).trim();
        }
        if (cleaned.startsWith("\"") && cleaned.endsWith("\"") && cleaned.length() >= 2) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        try {
            return Long.parseLong(cleaned);
        } catch (NumberFormatException ex) {
            throw new TrainingException(
                    ErrorCode.PRECONDITION_REQUIRED, "Cabeçalho If-Match possui formato inválido.");
        }
    }

    public String resolveTraceId(HttpServletRequest request) {
        Object attr = request != null ? request.getAttribute("traceId") : null;
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request != null ? request.getHeader("X-Request-Id") : null;
        return header != null && !header.isBlank() ? header : "none";
    }

    public ExerciseResponse toExerciseResponse(Exercise e) {
        return new ExerciseResponse(
                e.id(),
                e.name(),
                e.muscleGroup(),
                e.modality().name(),
                e.unit().name(),
                e.instructions(),
                e.accessibilityCaption(),
                e.mediaSource(),
                e.mediaLicense(),
                e.mediaAssetId(),
                e.mediaRequired(),
                e.archived(),
                e.archivedAt(),
                e.createdAt(),
                e.updatedAt(),
                e.version());
    }

    public ExercisePageResponse toExercisePageResponse(
            ExerciseCatalogUseCase.ExercisePageResult page) {
        return new ExercisePageResponse(
                page.items().stream().map(this::toExerciseResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public PlanSummaryResponse toPlanSummaryResponse(TrainingPlanUseCase.PlanSummaryResult s) {
        return new PlanSummaryResponse(
                s.plan().id(),
                s.plan().coachId(),
                s.plan().title(),
                s.plan().description(),
                s.plan().archived(),
                s.draftVersionId(),
                s.latestPublishedVersionNumber(),
                s.plan().createdAt(),
                s.plan().updatedAt());
    }

    public PlanPageResponse toPlanPageResponse(TrainingPlanUseCase.PlanPageResult page) {
        return new PlanPageResponse(
                page.items().stream().map(this::toPlanSummaryResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public List<TrainingPlanUseCase.DayInput> toDayInputs(List<PlanDayRequest> requests) {
        return requests.stream()
                .map(d ->
                        new TrainingPlanUseCase.DayInput(
                                d.ordinal(),
                                d.name(),
                                d.notes(),
                                d.exercises().stream()
                                        .map(ex ->
                                                new TrainingPlanUseCase.PrescribedExerciseInput(
                                                        ex.exerciseId(),
                                                        ex.ordinal(),
                                                        ex.targetSets(),
                                                        ex.repMin(),
                                                        ex.repMax(),
                                                        ex.durationSeconds(),
                                                        ex.restSeconds(),
                                                        ex.loadHint(),
                                                        ex.notes()))
                                        .toList()))
                .toList();
    }

    public PlanVersionResponse toPlanVersionResponse(
            PlanVersion pv, Map<UUID, Exercise> exercisesById) {
        List<PlanDayResponse> days =
                pv.days().stream().map(day -> toPlanDayResponse(day, exercisesById)).toList();
        return new PlanVersionResponse(
                pv.id(),
                pv.planId(),
                pv.versionNumber(),
                pv.status().name(),
                pv.titleSnapshot(),
                pv.descriptionSnapshot(),
                pv.publishedAt(),
                pv.updatedAt(),
                pv.version(),
                days);
    }

    public TrainingAssignmentResponse toAssignmentResponse(
            TrainingAssignmentUseCase.AssignmentDetailView detail) {
        TrainingAssignment a = detail.assignment();
        PlanVersionResponse versionResponse =
                detail.planVersion() != null
                        ? toPlanVersionResponse(detail.planVersion(), detail.exercisesById())
                        : null;
        return new TrainingAssignmentResponse(
                a.id(),
                a.studentId(),
                a.coachId(),
                a.planVersionId(),
                a.status().name(),
                a.validFrom(),
                a.validTo(),
                a.notes(),
                a.createdAt(),
                a.updatedAt(),
                a.version(),
                versionResponse);
    }

    public TrainingAssignmentPageResponse toAssignmentPageResponse(
            TrainingAssignmentUseCase.AssignmentPageResult page) {
        return new TrainingAssignmentPageResponse(
                page.items().stream().map(this::toAssignmentResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    private PlanDayResponse toPlanDayResponse(PlanDay day, Map<UUID, Exercise> exercisesById) {
        List<PrescribedExerciseResponse> items =
                day.exercises().stream()
                        .map(p ->
                                toPrescribedExerciseResponse(p, exercisesById.get(p.exerciseId())))
                        .toList();
        return new PlanDayResponse(day.id(), day.ordinal(), day.name(), day.notes(), items);
    }

    private PrescribedExerciseResponse toPrescribedExerciseResponse(
            PrescribedExercise p, Exercise ex) {
        return new PrescribedExerciseResponse(
                p.id(),
                p.exerciseId(),
                ex != null ? ex.name() : null,
                ex != null ? ex.muscleGroup() : null,
                ex != null ? ex.modality().name() : null,
                ex != null ? ex.unit().name() : null,
                ex != null ? ex.mediaAssetId() : null,
                ex != null && ex.archived(),
                p.ordinal(),
                p.targetSets(),
                p.repMin(),
                p.repMax(),
                p.durationSeconds(),
                p.restSeconds(),
                p.loadHint(),
                p.notes());
    }
}
