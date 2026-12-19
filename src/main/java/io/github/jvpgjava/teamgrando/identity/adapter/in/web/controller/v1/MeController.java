package io.github.jvpgjava.teamgrando.identity.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1.MeApiDocs;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MeProfileResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PermissionsResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.SessionResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.UpdateMeProfileRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.mapper.v1.IdentityHttpMapper;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ProfileAndSessionsUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public final class MeController implements MeApiDocs {

    private final ProfileAndSessionsUseCase profileAndSessionsUseCase;
    private final IdentityHttpMapper mapper;

    public MeController(
            ProfileAndSessionsUseCase profileAndSessionsUseCase, IdentityHttpMapper mapper) {
        this.profileAndSessionsUseCase = profileAndSessionsUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping
    public ResponseEntity<MeProfileResponse> getMe(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        ProfileAndSessionsUseCase.AccountProfileResult result =
                profileAndSessionsUseCase.getMyProfile(principal.accountId());
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(result.version()))
                .body(mapper.toMeProfileResponse(result));
    }

    @Override
    @PatchMapping
    public ResponseEntity<MeProfileResponse> updateMe(
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @Valid @RequestBody UpdateMeProfileRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        ProfileAndSessionsUseCase.AccountProfileResult result =
                profileAndSessionsUseCase.updateMyProfile(
                        new ProfileAndSessionsUseCase.UpdateMyProfileCommand(
                                principal.accountId(),
                                request.displayName(),
                                request.locale(),
                                request.timezone(),
                                expectedVersion,
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(result.version()))
                .body(mapper.toMeProfileResponse(result));
    }

    @Override
    @GetMapping("/permissions")
    public ResponseEntity<PermissionsResponse> getPermissions(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toPermissionsResponse(
                        profileAndSessionsUseCase.getMyPermissions(principal.accountId())));
    }

    @Override
    @GetMapping("/sessions")
    public ResponseEntity<List<SessionResponse>> listSessions(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toSessionResponses(
                        profileAndSessionsUseCase.listMySessions(
                                principal.accountId(), principal.sessionId())));
    }

    @Override
    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> revokeSession(
            @PathVariable("id") UUID sessionId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        profileAndSessionsUseCase.revokeMySession(
                principal.accountId(), sessionId, AuthTransportHelper.resolveTraceId(httpRequest));
        return ResponseEntity.noContent().build();
    }
}
