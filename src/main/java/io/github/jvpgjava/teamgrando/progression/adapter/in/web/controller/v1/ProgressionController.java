package io.github.jvpgjava.teamgrando.progression.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.apidocs.v1.ProgressionApiDocs;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.ProgressionOverviewResponse;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.mapper.v1.ProgressionHttpMapper;
import io.github.jvpgjava.teamgrando.progression.application.port.in.ProgressionUseCase;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public final class ProgressionController implements ProgressionApiDocs {

    private final ProgressionUseCase progressionUseCase;
    private final ProgressionHttpMapper mapper;

    public ProgressionController(
            ProgressionUseCase progressionUseCase, ProgressionHttpMapper mapper) {
        this.progressionUseCase = progressionUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/me/progression")
    public ResponseEntity<ProgressionOverviewResponse> getMyProgression(
            @RequestParam(required = false) UUID exerciseId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        ProgressionUseCase.ProgressionOverview overview =
                progressionUseCase.getMyProgression(
                        new ProgressionUseCase.MyProgressionQuery(
                                principal.accountId(), exerciseId, from, to));
        return ResponseEntity.ok(mapper.toResponse(overview));
    }

    @Override
    @GetMapping("/coach/students/{id}/progression")
    public ResponseEntity<ProgressionOverviewResponse> getStudentProgressionForCoach(
            @PathVariable("id") UUID studentId,
            @RequestParam(required = false) UUID exerciseId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        ProgressionUseCase.ProgressionOverview overview =
                progressionUseCase.getStudentProgressionForCoach(
                        new ProgressionUseCase.CoachProgressionQuery(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                studentId,
                                exerciseId,
                                from,
                                to));
        return ResponseEntity.ok(mapper.toResponse(overview));
    }
}
