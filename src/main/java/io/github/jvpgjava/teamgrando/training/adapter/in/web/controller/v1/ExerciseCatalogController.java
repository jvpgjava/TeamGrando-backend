package io.github.jvpgjava.teamgrando.training.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1.ExerciseCatalogApiDocs;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CreateExerciseRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.ExercisePageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.ExerciseResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdateExerciseRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1.TrainingHttpMapper;
import io.github.jvpgjava.teamgrando.training.application.port.in.ExerciseCatalogUseCase;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public final class ExerciseCatalogController implements ExerciseCatalogApiDocs {

    private final ExerciseCatalogUseCase exerciseCatalogUseCase;
    private final TrainingHttpMapper mapper;

    public ExerciseCatalogController(
            ExerciseCatalogUseCase exerciseCatalogUseCase, TrainingHttpMapper mapper) {
        this.exerciseCatalogUseCase = exerciseCatalogUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/exercises")
    public ResponseEntity<ExercisePageResponse> listExercises(
            @RequestParam(required = false) String muscleGroup,
            @RequestParam(required = false) ExerciseModality modality,
            @RequestParam(required = false, defaultValue = "false") Boolean includeArchived,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        ExerciseCatalogUseCase.ExercisePageResult page =
                exerciseCatalogUseCase.listExercises(
                        new ExerciseCatalogUseCase.ListExercisesQuery(
                                muscleGroup,
                                modality,
                                Boolean.TRUE.equals(includeArchived),
                                q,
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(mapper.toExercisePageResponse(page));
    }

    @Override
    @PostMapping("/admin/exercises")
    public ResponseEntity<ExerciseResponse> createExercise(
            @Valid @RequestBody CreateExerciseRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        Exercise created =
                exerciseCatalogUseCase.createExercise(
                        new ExerciseCatalogUseCase.CreateExerciseCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                request.name(),
                                request.muscleGroup(),
                                request.modality(),
                                request.unit(),
                                request.instructions(),
                                request.accessibilityCaption(),
                                request.mediaSource(),
                                request.mediaLicense(),
                                request.mediaAssetId(),
                                Boolean.TRUE.equals(request.mediaRequired()),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag(mapper.toEtag(created.version()))
                .body(mapper.toExerciseResponse(created));
    }

    @Override
    @PatchMapping("/admin/exercises/{id}")
    public ResponseEntity<ExerciseResponse> updateExercise(
            @PathVariable("id") UUID exerciseId,
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @Valid @RequestBody UpdateExerciseRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        Exercise updated =
                exerciseCatalogUseCase.updateExercise(
                        new ExerciseCatalogUseCase.UpdateExerciseCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                exerciseId,
                                request.name(),
                                request.muscleGroup(),
                                request.modality(),
                                request.unit(),
                                request.instructions(),
                                request.accessibilityCaption(),
                                request.mediaSource(),
                                request.mediaLicense(),
                                request.mediaAssetId(),
                                Boolean.TRUE.equals(request.clearMediaAsset()),
                                request.mediaRequired(),
                                request.archived(),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(updated.version()))
                .body(mapper.toExerciseResponse(updated));
    }
}
