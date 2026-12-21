package io.github.jvpgjava.teamgrando.health.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.apidocs.v1.CoachHealthApiDocs;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.SharedHealthSummaryResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.mapper.v1.HealthHttpMapper;
import io.github.jvpgjava.teamgrando.health.application.port.in.HealthUseCase;
import jakarta.servlet.http.HttpServletRequest;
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
@RequestMapping("/api/v1/coach/students")
public final class CoachHealthController implements CoachHealthApiDocs {

    private final HealthUseCase healthUseCase;
    private final HealthHttpMapper mapper;

    public CoachHealthController(HealthUseCase healthUseCase, HealthHttpMapper mapper) {
        this.healthUseCase = healthUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/{id}/shared-health-summary")
    public ResponseEntity<SharedHealthSummaryResponse> getSharedHealthSummary(
            @PathVariable("id") UUID studentId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toSharedSummaryResponse(
                        healthUseCase.getSharedHealthSummary(
                                new HealthUseCase.SharedHealthSummaryQuery(
                                        new HealthUseCase.Actor(
                                                principal.accountId(),
                                                principal.roles(),
                                                principal.mfaEnrollmentRequired()),
                                        studentId,
                                        from,
                                        to,
                                        mapper.resolveTraceId(httpRequest)))));
    }
}
