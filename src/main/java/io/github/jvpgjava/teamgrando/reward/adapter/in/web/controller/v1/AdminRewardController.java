package io.github.jvpgjava.teamgrando.reward.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.apidocs.v1.AdminRewardApiDocs;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.CreateRewardProductRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionPageResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RewardProductResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.TransitionRedemptionRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.UpdateRewardProductRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.mapper.v1.RewardHttpMapper;
import io.github.jvpgjava.teamgrando.reward.application.port.in.RewardUseCase;
import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public final class AdminRewardController implements AdminRewardApiDocs {

    private final RewardUseCase rewardUseCase;
    private final RewardHttpMapper mapper;

    public AdminRewardController(RewardUseCase rewardUseCase, RewardHttpMapper mapper) {
        this.rewardUseCase = rewardUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/rewards")
    public ResponseEntity<List<RewardProductResponse>> listAdminProducts(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                rewardUseCase.listAdminRewards(toActor(principal)).stream()
                        .map(mapper::toProductResponse)
                        .toList());
    }

    @Override
    @PostMapping("/rewards")
    public ResponseEntity<RewardProductResponse> createProduct(
            @Valid @RequestBody CreateRewardProductRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        RewardProduct created =
                rewardUseCase.createProduct(
                        new RewardUseCase.CreateProductCommand(
                                toActor(principal),
                                request.code(),
                                request.title(),
                                request.description(),
                                request.kind(),
                                request.priceGc(),
                                request.stockAvailable(),
                                request.perStudentLimit(),
                                request.policyVersion(),
                                request.status(),
                                request.validFrom(),
                                request.validTo(),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.ETAG, mapper.toEtag(created.version()))
                .body(mapper.toProductResponse(created));
    }

    @Override
    @PatchMapping("/rewards/{id}")
    public ResponseEntity<RewardProductResponse> updateProduct(
            @PathVariable("id") UUID productId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateRewardProductRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        RewardProduct updated =
                rewardUseCase.updateProduct(
                        new RewardUseCase.UpdateProductCommand(
                                toActor(principal),
                                productId,
                                request.title(),
                                request.description(),
                                request.priceGc(),
                                request.stockAvailable(),
                                request.perStudentLimit(),
                                Boolean.TRUE.equals(request.clearPerStudentLimit()),
                                request.policyVersion(),
                                request.status(),
                                request.validFrom(),
                                request.validTo(),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, mapper.toEtag(updated.version()))
                .body(mapper.toProductResponse(updated));
    }

    @Override
    @GetMapping("/redemptions")
    public ResponseEntity<RedemptionPageResponse> listAdminRedemptions(
            @RequestParam(value = "status", required = false) RedemptionStatus status,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "limit", required = false) Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toPageResponse(
                        rewardUseCase.listAdminRedemptions(
                                new RewardUseCase.ListAdminRedemptionsQuery(
                                        toActor(principal),
                                        status,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @PostMapping("/redemptions/{id}/transition")
    public ResponseEntity<RedemptionResponse> transitionRedemption(
            @PathVariable("id") UUID redemptionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody TransitionRedemptionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toRedemptionResponse(
                        rewardUseCase.transitionRedemption(
                                new RewardUseCase.TransitionRedemptionCommand(
                                        toActor(principal),
                                        redemptionId,
                                        request.targetStatus(),
                                        request.reason(),
                                        request.fulfillmentRef(),
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    private static RewardUseCase.Actor toActor(AuthenticatedPrincipal principal) {
        return new RewardUseCase.Actor(
                principal.accountId(), principal.roles(), principal.mfaEnrollmentRequired());
    }
}
