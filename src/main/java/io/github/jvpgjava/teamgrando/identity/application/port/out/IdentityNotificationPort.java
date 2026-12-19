package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import java.time.Instant;
import java.util.UUID;

public interface IdentityNotificationPort {

    void sendInvitation(
            EmailAddress email,
            String displayName,
            UUID invitationId,
            String rawToken,
            Instant expiresAt);

    void sendPasswordReset(
            EmailAddress email, String displayName, String rawToken, Instant expiresAt);
}
