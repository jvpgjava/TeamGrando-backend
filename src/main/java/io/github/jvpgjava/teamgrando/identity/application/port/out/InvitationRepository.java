package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.Invitation;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository {

    Optional<Invitation> findByTokenHash(String tokenHash);

    void revokePendingByAccountId(UUID accountId, Instant now);

    Invitation save(Invitation invitation);
}
