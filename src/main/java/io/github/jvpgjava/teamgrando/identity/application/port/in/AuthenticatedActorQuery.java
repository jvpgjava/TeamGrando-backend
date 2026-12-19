package io.github.jvpgjava.teamgrando.identity.application.port.in;

import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AuthenticatedActorQuery {

    Optional<AuthenticatedActor> findActiveActor(UUID accountId, UUID sessionId);

    record AuthenticatedActor(
            UUID accountId, UUID sessionId, Set<Role> roles, boolean mfaEnrollmentRequired) {}
}
