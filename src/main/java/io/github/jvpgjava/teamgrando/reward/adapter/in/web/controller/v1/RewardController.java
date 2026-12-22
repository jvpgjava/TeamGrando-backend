package io.github.jvpgjava.teamgrando.reward.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.apidocs.v1.RewardApiDocs;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.CancelRedemptionRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.CreateRedemptionRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionPageResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RewardCatalogResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.mapper.v1.RewardHttpMapper;
import io.github.jvpgjava.teamgrando.reward.application.port.in.RewardUseCase;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public final class RewardController implements RewardApiDocs {

    private final RewardUseCase rewardUseCase;
    private final RewardHttpMapper mapper;

    public RewardController(RewardUseCase rewardUseCase, RewardHttpMapper mapper) {
        this.rewardUseCase = rewardUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/rewards")
    public ResponseEntity<RewardCatalogResponse> listCatalog() {
        return ResponseEntity.ok(mapper.toCatalogResponse(rewardUseCase.listPublicRewards()));
    }

    @Override
    @PostMapping("/me/redemptions")
    public ResponseEntity<RedemptionResponse> requestRedemption(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CreateRedemptionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        int qty = request.quantity() != null ? request.quantity() : 1;
        RewardRedemption redemption =
                rewardUseCase.requestRedemption(
                        new RewardUseCase.RequestRedemptionCommand(
                                principal.accountId(),
                                request.productId(),
                                qty,
                                idempotencyKey,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toRedemptionResponse(redemption));
    }

    @Override
    @GetMapping("/me/redemptions")
    public ResponseEntity<RedemptionPageResponse> listMyRedemptions(
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "limit", required = false) Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toPageResponse(
                        rewardUseCase.listMyRedemptions(
                                new RewardUseCase.ListMyRedemptionsQuery(
                                        principal.accountId(),
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @GetMapping("/me/redemptions/{id}")
    public ResponseEntity<RedemptionResponse> getMyRedemption(
            @PathVariable("id") UUID redemptionId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toRedemptionResponse(
                        rewardUseCase.getMyRedemption(principal.accountId(), redemptionId)));
    }

    @Override
    @PostMapping("/me/redemptions/{id}/cancel")
    public ResponseEntity<RedemptionResponse> cancelMyRedemption(
            @PathVariable("id") UUID redemptionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) CancelRedemptionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(
                mapper.toRedemptionResponse(
                        rewardUseCase.cancelMyRedemption(
                                new RewardUseCase.CancelRedemptionCommand(
                                        principal.accountId(),
                                        redemptionId,
                                        reason,
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }
}
