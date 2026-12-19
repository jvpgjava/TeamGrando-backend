package io.github.jvpgjava.teamgrando.identity.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1.MfaApiDocs;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaEnrollResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaVerifyRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaVerifyResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.mapper.v1.IdentityHttpMapper;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.application.port.in.MfaUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/mfa")
public final class MfaController implements MfaApiDocs {

    private final MfaUseCase mfaUseCase;
    private final IdentityHttpMapper mapper;

    public MfaController(MfaUseCase mfaUseCase, IdentityHttpMapper mapper) {
        this.mfaUseCase = mfaUseCase;
        this.mapper = mapper;
    }

    @Override
    @PostMapping("/enroll")
    public ResponseEntity<MfaEnrollResponse> enroll(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        MfaUseCase.MfaEnrollmentResult result =
                mfaUseCase.enroll(
                        principal.accountId(), AuthTransportHelper.resolveTraceId(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .body(mapper.toMfaEnrollResponse(result));
    }

    @Override
    @PostMapping("/verify")
    public ResponseEntity<MfaVerifyResponse> verify(
            @Valid @RequestBody MfaVerifyRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        MfaUseCase.MfaVerificationResult result =
                mfaUseCase.verify(
                        new MfaUseCase.VerifyMfaCommand(
                                principal.accountId(),
                                request.otpCode(),
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .body(mapper.toMfaVerifyResponse(result));
    }
}
