package io.github.jvpgjava.teamgrando.season.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.apidocs.v1.SeasonApiDocs;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.MySeasonStatusResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.OptInParticipationRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.RankingPageResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonParticipationResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.mapper.v1.SeasonHttpMapper;
import io.github.jvpgjava.teamgrando.season.application.port.in.SeasonUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public final class SeasonController implements SeasonApiDocs {

    private final SeasonUseCase seasonUseCase;
    private final SeasonHttpMapper mapper;

    public SeasonController(SeasonUseCase seasonUseCase, SeasonHttpMapper mapper) {
        this.seasonUseCase = seasonUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/seasons")
    public ResponseEntity<List<SeasonResponse>> listSeasons(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                seasonUseCase.listSeasons().stream().map(mapper::toSeasonResponse).toList());
    }

    @Override
    @GetMapping("/seasons/{id}/ranking")
    public ResponseEntity<RankingPageResponse> getRanking(
            @PathVariable("id") UUID seasonId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toRankingPageResponse(
                        seasonUseCase.getRanking(
                                new SeasonUseCase.RankingQuery(
                                        seasonId, cursor, limit != null ? limit : 20))));
    }

    @Override
    @GetMapping("/me/seasons/{id}")
    public ResponseEntity<MySeasonStatusResponse> getMySeasonStatus(
            @PathVariable("id") UUID seasonId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toMyStatusResponse(
                        seasonUseCase.getMySeasonStatus(principal.accountId(), seasonId)));
    }

    @Override
    @PostMapping("/seasons/{id}/participation")
    public ResponseEntity<SeasonParticipationResponse> optIn(
            @PathVariable("id") UUID seasonId,
            @Valid @RequestBody(required = false) OptInParticipationRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        String handle = request != null ? request.displayHandle() : null;
        return ResponseEntity.ok(
                mapper.toParticipationResponse(
                        seasonUseCase.optIn(
                                new SeasonUseCase.OptInCommand(
                                        principal.accountId(),
                                        seasonId,
                                        handle,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @DeleteMapping("/seasons/{id}/participation")
    public ResponseEntity<Void> optOut(
            @PathVariable("id") UUID seasonId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        seasonUseCase.optOut(
                new SeasonUseCase.OptOutCommand(
                        principal.accountId(), seasonId, mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.noContent().build();
    }
}
