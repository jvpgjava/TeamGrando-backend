package io.github.jvpgjava.teamgrando.identity.application.port.in;

import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public interface AuthUseCase {

    AuthTokensResult login(LoginCommand command);

    AuthTokensResult refresh(RefreshCommand command);

    void logout(LogoutCommand command);

    AcceptInvitationResult acceptInvitation(AcceptInvitationCommand command);

    void requestPasswordReset(PasswordResetRequestCommand command);

    void resetPassword(ResetPasswordCommand command);

    record LoginCommand(
            String email,
            String password,
            String otpCode,
            String recoveryCode,
            SessionTransport transport,
            String deviceLabel,
            String userAgent,
            String clientIp,
            String traceId) {}

    record RefreshCommand(
            String refreshToken,
            SessionTransport expectedTransport,
            String userAgent,
            String clientIp,
            String traceId) {}

    record LogoutCommand(UUID actorId, UUID sessionId, String refreshToken, String traceId) {}

    record AcceptInvitationCommand(
            String token,
            String password,
            String displayName,
            String termsPolicyVersion,
            String privacyPolicyVersion,
            boolean age18Confirmed,
            String traceId) {}

    record PasswordResetRequestCommand(String email, String clientIp, String traceId) {}

    record ResetPasswordCommand(String token, String newPassword, String traceId) {}

    record AuthTokensResult(
            UUID accountId,
            UUID sessionId,
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt,
            Set<Role> roles,
            boolean mfaEnrollmentRequired) {}

    record AcceptInvitationResult(UUID accountId, String email, String displayName) {}
}
