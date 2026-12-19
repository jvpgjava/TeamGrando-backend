package io.github.jvpgjava.teamgrando.identity.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AcceptInvitationResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AdminAccountResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AuthTokensResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CoachAssignmentResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.ConsentResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.InvitationResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MeProfileResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaEnrollResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaVerifyResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PermissionsResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PrivacyRequestResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.SessionResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.StudentPageResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.StudentSummaryResponse;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AdminIdentityUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ConsentAndPrivacyUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.MfaUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ProfileAndSessionsUseCase;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class IdentityHttpMapper {

    public AuthTokensResponse toAuthTokensResponse(
            AuthUseCase.AuthTokensResult result, boolean includeRefreshTokenInBody) {
        return new AuthTokensResponse(
                result.accountId(),
                result.sessionId(),
                "Bearer",
                result.accessToken(),
                result.accessTokenExpiresAt(),
                includeRefreshTokenInBody ? result.refreshToken() : null,
                result.refreshTokenExpiresAt(),
                mapRoles(result.roles()),
                result.mfaEnrollmentRequired());
    }

    public AcceptInvitationResponse toAcceptInvitationResponse(
            AuthUseCase.AcceptInvitationResult result) {
        return new AcceptInvitationResponse(
                result.accountId(), result.email(), result.displayName());
    }

    public MfaEnrollResponse toMfaEnrollResponse(MfaUseCase.MfaEnrollmentResult result) {
        return new MfaEnrollResponse(result.secret(), result.otpauthUri());
    }

    public MfaVerifyResponse toMfaVerifyResponse(MfaUseCase.MfaVerificationResult result) {
        return new MfaVerifyResponse(result.enabled(), result.recoveryCodes());
    }

    public MeProfileResponse toMeProfileResponse(
            ProfileAndSessionsUseCase.AccountProfileResult result) {
        return new MeProfileResponse(
                result.id(),
                result.email(),
                result.displayName(),
                result.status().name(),
                result.locale(),
                result.timezone(),
                result.ageVerified(),
                result.mfaRequired(),
                result.mfaEnabled(),
                mapRoles(result.roles()),
                result.version());
    }

    public PermissionsResponse toPermissionsResponse(
            ProfileAndSessionsUseCase.PermissionsResult result) {
        return new PermissionsResponse(
                result.accountId(),
                mapRoles(result.roles()),
                result.capabilities(),
                result.healthDataEnabled(),
                result.pilotAdultOnly());
    }

    public List<SessionResponse> toSessionResponses(
            List<ProfileAndSessionsUseCase.SessionView> sessions) {
        return sessions.stream()
                .map(s ->
                        new SessionResponse(
                                s.id(),
                                s.transport().name(),
                                s.deviceLabel(),
                                s.userAgentMasked(),
                                s.ipMasked(),
                                s.createdAt(),
                                s.lastUsedAt(),
                                s.expiresAt(),
                                s.current()))
                .toList();
    }

    public ConsentResponse toConsentResponse(ConsentRecord record) {
        return new ConsentResponse(
                record.id(),
                record.policyVersion(),
                record.purpose().name(),
                record.choice().name(),
                record.recordedAt());
    }

    public PrivacyRequestResponse toPrivacyRequestResponse(
            ConsentAndPrivacyUseCase.PrivacyRequestResult result) {
        return new PrivacyRequestResponse(
                result.id(),
                result.requestType().name(),
                result.status().name(),
                result.reason(),
                result.requestedAt(),
                result.updatedAt());
    }

    public StudentSummaryResponse toStudentSummaryResponse(
            AdminIdentityUseCase.StudentSummary summary) {
        return new StudentSummaryResponse(
                summary.id(),
                summary.email(),
                summary.displayName(),
                summary.status().name(),
                summary.createdAt(),
                summary.version());
    }

    public StudentPageResponse toStudentPageResponse(AdminIdentityUseCase.StudentPageResult page) {
        return new StudentPageResponse(
                page.items().stream().map(this::toStudentSummaryResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public InvitationResponse toInvitationResponse(
            AdminIdentityUseCase.InvitationIssuedResult result) {
        return new InvitationResponse(
                result.invitationId(), result.accountId(), result.expiresAt());
    }

    public AdminAccountResponse toAdminAccountResponse(
            AdminIdentityUseCase.AdminAccountResult result) {
        return new AdminAccountResponse(
                result.id(),
                result.email(),
                result.displayName(),
                result.status().name(),
                mapRoles(result.roles()),
                result.version());
    }

    public CoachAssignmentResponse toCoachAssignmentResponse(
            AdminIdentityUseCase.CoachAssignmentResult result) {
        return new CoachAssignmentResponse(
                result.id(),
                result.coachId(),
                result.studentId(),
                result.validFrom(),
                result.validTo(),
                result.revokedAt());
    }

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new IdentityException(
                    ErrorCode.PRECONDITION_REQUIRED,
                    "O cabeçalho If-Match é obrigatório para esta operação.");
        }
        String cleaned = ifMatchHeader.trim();
        if (cleaned.startsWith("W/")) {
            cleaned = cleaned.substring(2).trim();
        }
        if (cleaned.startsWith("\"") && cleaned.endsWith("\"") && cleaned.length() >= 2) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        try {
            long version = Long.parseLong(cleaned);
            if (version < 0) {
                throw new NumberFormatException("negative");
            }
            return version;
        } catch (NumberFormatException ex) {
            throw new IdentityException(
                    ErrorCode.PRECONDITION_REQUIRED, "Cabeçalho If-Match em formato inválido.");
        }
    }

    private static Set<String> mapRoles(Set<Role> roles) {
        return roles.stream().map(Role::name).collect(Collectors.toCollection(TreeSet::new));
    }
}
