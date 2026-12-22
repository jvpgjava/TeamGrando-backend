package io.github.jvpgjava.teamgrando.season.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.apidocs.v1.AdminSeasonApiDocs;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CloseSeasonRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CloseSeasonResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CreateSeasonRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.UpdateSeasonRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.mapper.v1.SeasonHttpMapper;
import io.github.jvpgjava.teamgrando.season.application.port.in.SeasonUseCase;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/seasons")
public final class AdminSeasonController implements AdminSeasonApiDocs {

    private final SeasonUseCase seasonUseCase;
    private final SeasonHttpMapper mapper;

    public AdminSeasonController(SeasonUseCase seasonUseCase, SeasonHttpMapper mapper) {
        this.seasonUseCase = seasonUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping
    public ResponseEntity<List<SeasonResponse>> listAdminSeasons(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                seasonUseCase.listAdminSeasons(toActor(principal)).stream()
                        .map(mapper::toSeasonResponse)
                        .toList());
    }

    @Override
    @PostMapping
    public ResponseEntity<SeasonResponse> createSeason(
            @Valid @RequestBody CreateSeasonRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        SeasonPeriod created =
                seasonUseCase.createSeason(
                        new SeasonUseCase.CreateSeasonCommand(
                                toActor(principal),
                                request.code(),
                                request.title(),
                                request.startAt(),
                                request.endAt(),
                                request.timezone(),
                                request.reviewWindowHours() != null
                                        ? request.reviewWindowHours()
                                        : 48,
                                request.ruleVersion() != null ? request.ruleVersion() : 1,
                                request.rewardPolicy(),
                                mapper.toTierInputs(request.tiers()),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.ETAG, mapper.toEtag(created.version()))
                .body(mapper.toSeasonResponse(created));
    }

    @Override
    @PatchMapping("/{id}")
    public ResponseEntity<SeasonResponse> updateSeason(
            @PathVariable("id") UUID seasonId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateSeasonRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        SeasonPeriod updated =
                seasonUseCase.updateSeason(
                        new SeasonUseCase.UpdateSeasonCommand(
                                toActor(principal),
                                seasonId,
                                request.title(),
                                request.startAt(),
                                request.endAt(),
                                request.timezone(),
                                request.reviewWindowHours(),
                                request.ruleVersion(),
                                request.rewardPolicy(),
                                mapper.toTierInputs(request.tiers()),
                                request.status(),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, mapper.toEtag(updated.version()))
                .body(mapper.toSeasonResponse(updated));
    }

    @Override
    @PostMapping("/{id}/close")
    public ResponseEntity<CloseSeasonResponse> closeSeason(
            @PathVariable("id") UUID seasonId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) CloseSeasonRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        boolean force =
                request != null && Boolean.TRUE.equals(request.forceBeforeReviewWindowEnd());
        return ResponseEntity.ok(
                mapper.toCloseSeasonResponse(
                        seasonUseCase.closeSeason(
                                new SeasonUseCase.CloseSeasonCommand(
                                        toActor(principal),
                                        seasonId,
                                        idempotencyKey,
                                        force,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    private static SeasonUseCase.Actor toActor(AuthenticatedPrincipal principal) {
        return new SeasonUseCase.Actor(
                principal.accountId(), principal.roles(), principal.mfaEnrollmentRequired());
    }
}
