package io.github.jvpgjava.teamgrando.identity.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1.AuthApiDocs;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AcceptInvitationRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AcceptInvitationResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AuthTokensResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.GenericAcceptedResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.LoginRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.LogoutRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PasswordResetConfirmRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PasswordResetRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.RefreshRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.mapper.v1.IdentityHttpMapper;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthUseCase;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public final class AuthController implements AuthApiDocs {

    private final AuthUseCase authUseCase;
    private final IdentityHttpMapper mapper;
    private final AuthTransportHelper transportHelper;
    private final TimeProvider timeProvider;

    public AuthController(
            AuthUseCase authUseCase,
            IdentityHttpMapper mapper,
            AuthTransportHelper transportHelper,
            TimeProvider timeProvider) {
        this.authUseCase = authUseCase;
        this.mapper = mapper;
        this.transportHelper = transportHelper;
        this.timeProvider = timeProvider;
    }

    @Override
    @PostMapping("/login")
    public ResponseEntity<AuthTokensResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        SessionTransport transport = transportHelper.resolveTransport(httpRequest);
        AuthUseCase.AuthTokensResult result =
                authUseCase.login(
                        new AuthUseCase.LoginCommand(
                                request.email(),
                                request.password(),
                                request.otpCode(),
                                request.recoveryCode(),
                                transport,
                                request.deviceLabel(),
                                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                                transportHelper.resolveClientIp(httpRequest),
                                AuthTransportHelper.resolveTraceId(httpRequest)));

        boolean mobileTransport = transport == SessionTransport.MOBILE_BODY;
        if (!mobileTransport) {
            transportHelper.writeWebAuthCookies(
                    httpResponse,
                    result.refreshToken(),
                    result.refreshTokenExpiresAt(),
                    timeProvider.now());
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .body(mapper.toAuthTokensResponse(result, mobileTransport));
    }

    @Override
    @PostMapping("/refresh")
    public ResponseEntity<AuthTokensResponse> refresh(
            @Valid @RequestBody(required = false) RefreshRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        SessionTransport transport = transportHelper.resolveTransport(httpRequest);
        String refreshToken;
        if (transport == SessionTransport.MOBILE_BODY) {
            refreshToken = request != null ? request.refreshToken() : null;
        } else {
            transportHelper.enforceWebCookieCsrfAndOrigin(httpRequest);
            refreshToken = transportHelper.readRefreshCookie(httpRequest);
        }

        AuthUseCase.AuthTokensResult result =
                authUseCase.refresh(
                        new AuthUseCase.RefreshCommand(
                                refreshToken,
                                transport,
                                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                                transportHelper.resolveClientIp(httpRequest),
                                AuthTransportHelper.resolveTraceId(httpRequest)));

        boolean mobileTransport = transport == SessionTransport.MOBILE_BODY;
        if (!mobileTransport) {
            transportHelper.writeWebAuthCookies(
                    httpResponse,
                    result.refreshToken(),
                    result.refreshTokenExpiresAt(),
                    timeProvider.now());
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .body(mapper.toAuthTokensResponse(result, mobileTransport));
    }

    @Override
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @Valid @RequestBody(required = false) LogoutRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        SessionTransport transport = transportHelper.resolveTransport(httpRequest);
        String refreshToken;
        if (transport == SessionTransport.MOBILE_BODY) {
            refreshToken = request != null ? request.refreshToken() : null;
        } else {
            String cookieRefresh = transportHelper.readRefreshCookie(httpRequest);
            if (cookieRefresh != null) {
                transportHelper.enforceWebCookieCsrfAndOrigin(httpRequest);
            }
            refreshToken = cookieRefresh;
            transportHelper.clearWebAuthCookies(httpResponse);
        }

        authUseCase.logout(
                new AuthUseCase.LogoutCommand(
                        principal != null ? principal.accountId() : null,
                        principal != null ? principal.sessionId() : null,
                        refreshToken,
                        AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.noContent().build();
    }

    @Override
    @PostMapping("/invitations/accept")
    public ResponseEntity<AcceptInvitationResponse> acceptInvitation(
            @Valid @RequestBody AcceptInvitationRequest request, HttpServletRequest httpRequest) {
        AuthUseCase.AcceptInvitationResult result =
                authUseCase.acceptInvitation(
                        new AuthUseCase.AcceptInvitationCommand(
                                request.token(),
                                request.password(),
                                request.displayName(),
                                request.termsPolicyVersion(),
                                request.privacyPolicyVersion(),
                                Boolean.TRUE.equals(request.age18Confirmed()),
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok(mapper.toAcceptInvitationResponse(result));
    }

    @Override
    @PostMapping("/password/reset-request")
    public ResponseEntity<GenericAcceptedResponse> requestPasswordReset(
            @Valid @RequestBody PasswordResetRequest request, HttpServletRequest httpRequest) {
        authUseCase.requestPasswordReset(
                new AuthUseCase.PasswordResetRequestCommand(
                        request.email(),
                        transportHelper.resolveClientIp(httpRequest),
                        AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok(
                new GenericAcceptedResponse(
                        "Se o e-mail estiver ativo, enviaremos as instruções de redefinição."));
    }

    @Override
    @PostMapping("/password/reset")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody PasswordResetConfirmRequest request,
            HttpServletRequest httpRequest) {
        authUseCase.resetPassword(
                new AuthUseCase.ResetPasswordCommand(
                        request.token(),
                        request.newPassword(),
                        AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.noContent().build();
    }
}
