package io.github.jvpgjava.teamgrando.game.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.apidocs.v1.AdminGameApiDocs;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.ActivateGameRuleRequest;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.CreateGameRuleRequest;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.CreateReversalRequest;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.GameRuleResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.ReversalResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.mapper.v1.GameHttpMapper;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/game")
public final class AdminGameController implements AdminGameApiDocs {

    private final GameEconomyUseCase gameEconomyUseCase;
    private final GameHttpMapper mapper;

    public AdminGameController(GameEconomyUseCase gameEconomyUseCase, GameHttpMapper mapper) {
        this.gameEconomyUseCase = gameEconomyUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/rules")
    public ResponseEntity<List<GameRuleResponse>> listRules(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                gameEconomyUseCase.listRules(toAdminActor(principal)).stream()
                        .map(mapper::toRuleResponse)
                        .toList());
    }

    @Override
    @PostMapping("/rules")
    public ResponseEntity<GameRuleResponse> createRule(
            @Valid @RequestBody CreateGameRuleRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toRuleResponse(
                                gameEconomyUseCase.createRule(
                                        new GameEconomyUseCase.CreateRuleCommand(
                                                toAdminActor(principal),
                                                request.eventType(),
                                                request.xpDelta(),
                                                request.psDelta(),
                                                request.gcDelta(),
                                                request.dailyCap(),
                                                request.description(),
                                                mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @PostMapping("/rules/{id}/activate")
    public ResponseEntity<GameRuleResponse> activateRule(
            @PathVariable("id") UUID ruleId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) ActivateGameRuleRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toRuleResponse(
                        gameEconomyUseCase.activateRule(
                                new GameEconomyUseCase.ActivateRuleCommand(
                                        toAdminActor(principal),
                                        ruleId,
                                        request != null ? request.activeFrom() : null,
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @PostMapping("/reversals")
    public ResponseEntity<ReversalResponse> createReversal(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CreateReversalRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toReversalResponse(
                                gameEconomyUseCase.createReversal(
                                        new GameEconomyUseCase.CreateReversalCommand(
                                                toAdminActor(principal),
                                                request.sourceEntryId(),
                                                request.amount(),
                                                request.reason(),
                                                idempotencyKey,
                                                mapper.resolveTraceId(httpRequest)))));
    }

    private static GameEconomyUseCase.AdminActor toAdminActor(AuthenticatedPrincipal principal) {
        return new GameEconomyUseCase.AdminActor(
                principal.accountId(), principal.roles(), principal.mfaEnrollmentRequired());
    }
}
