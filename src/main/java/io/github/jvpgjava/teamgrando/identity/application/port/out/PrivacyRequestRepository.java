package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequest;
import java.util.Optional;
import java.util.UUID;

public interface PrivacyRequestRepository {

    Optional<PrivacyRequest> findById(UUID id);

    Optional<PrivacyRequest> findByAccountIdAndIdempotencyKey(UUID accountId, UUID idempotencyKey);

    PrivacyRequest save(PrivacyRequest request);
}
