package io.github.jvpgjava.teamgrando.identity.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1.ConsentAndPrivacyApiDocs;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.ConsentResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CreatePrivacyRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PrivacyRequestResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.RecordConsentRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.mapper.v1.IdentityHttpMapper;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ConsentAndPrivacyUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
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
@RequestMapping("/api/v1/me")
public final class ConsentAndPrivacyController implements ConsentAndPrivacyApiDocs {

    private final ConsentAndPrivacyUseCase consentAndPrivacyUseCase;
    private final IdentityHttpMapper mapper;

    public ConsentAndPrivacyController(
            ConsentAndPrivacyUseCase consentAndPrivacyUseCase, IdentityHttpMapper mapper) {
        this.consentAndPrivacyUseCase = consentAndPrivacyUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/consents")
    public ResponseEntity<List<ConsentResponse>> listConsents(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        List<ConsentResponse> items =
                consentAndPrivacyUseCase.listMyConsents(principal.accountId()).stream()
                        .map(mapper::toConsentResponse)
                        .toList();
        return ResponseEntity.ok(items);
    }

    @Override
    @PostMapping("/consents")
    public ResponseEntity<ConsentResponse> recordConsent(
            @Valid @RequestBody RecordConsentRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        ConsentResponse created =
                mapper.toConsentResponse(
                        consentAndPrivacyUseCase.recordConsent(
                                new ConsentAndPrivacyUseCase.RecordConsentCommand(
                                        principal.accountId(),
                                        request.policyVersion(),
                                        request.purpose(),
                                        request.choice(),
                                        AuthTransportHelper.resolveTraceId(httpRequest))));
        return ResponseEntity.created(URI.create("/api/v1/me/consents/" + created.id()))
                .body(created);
    }

    @Override
    @PostMapping("/privacy-requests")
    public ResponseEntity<PrivacyRequestResponse> createPrivacyRequest(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CreatePrivacyRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        ConsentAndPrivacyUseCase.PrivacyRequestResult result =
                consentAndPrivacyUseCase.submitPrivacyRequest(
                        new ConsentAndPrivacyUseCase.SubmitPrivacyRequestCommand(
                                principal.accountId(),
                                request.requestType(),
                                request.reason(),
                                idempotencyKey,
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        PrivacyRequestResponse body = mapper.toPrivacyRequestResponse(result);
        if (result.replayed()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.created(URI.create("/api/v1/me/privacy-requests/" + body.id()))
                .body(body);
    }

    @Override
    @GetMapping("/privacy-requests/{id}")
    public ResponseEntity<PrivacyRequestResponse> getPrivacyRequest(
            @PathVariable("id") UUID requestId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toPrivacyRequestResponse(
                        consentAndPrivacyUseCase.getMyPrivacyRequest(
                                principal.accountId(), requestId)));
    }
}
