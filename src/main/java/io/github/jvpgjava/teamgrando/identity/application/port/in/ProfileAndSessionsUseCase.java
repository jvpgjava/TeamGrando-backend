package io.github.jvpgjava.teamgrando.identity.application.port.in;

import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ProfileAndSessionsUseCase {

    AccountProfileResult getMyProfile(UUID actorId);

    AccountProfileResult updateMyProfile(UpdateMyProfileCommand command);

    PermissionsResult getMyPermissions(UUID actorId);

    List<SessionView> listMySessions(UUID actorId, UUID currentSessionId);

    void revokeMySession(UUID actorId, UUID sessionId, String traceId);

    record UpdateMyProfileCommand(
            UUID actorId,
            String displayName,
            String locale,
            String timezone,
            long expectedVersion,
            String traceId) {}

    record AccountProfileResult(
            UUID id,
            String email,
            String displayName,
            AccountStatus status,
            String locale,
            String timezone,
            boolean ageVerified,
            boolean mfaRequired,
            boolean mfaEnabled,
            Set<Role> roles,
            long version) {}

    record PermissionsResult(
            UUID accountId,
            Set<Role> roles,
            Set<String> capabilities,
            boolean healthDataEnabled,
            boolean pilotAdultOnly) {}

    record SessionView(
            UUID id,
            SessionTransport transport,
            String deviceLabel,
            String userAgentMasked,
            String ipMasked,
            Instant createdAt,
            Instant lastUsedAt,
            Instant expiresAt,
            boolean current) {}
}
