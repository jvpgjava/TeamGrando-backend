package io.github.jvpgjava.teamgrando.identity.adapter.out.security;

import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class NoOpIdentityNotificationAdapter implements IdentityNotificationPort {

    private static final Logger log =
            LoggerFactory.getLogger(NoOpIdentityNotificationAdapter.class);

    @Override
    public void sendInvitation(
            EmailAddress email,
            String displayName,
            UUID invitationId,
            String rawToken,
            Instant expiresAt) {
        // Never log plaintext token, password, or sensitive personal data.
        log.info(
                "Identity notification queued event=INVITATION invitationId={} expiresAt={}",
                invitationId,
                expiresAt);
    }

    @Override
    public void sendPasswordReset(
            EmailAddress email, String displayName, String rawToken, Instant expiresAt) {
        log.info("Identity notification queued event=PASSWORD_RESET expiresAt={}", expiresAt);
    }
}
