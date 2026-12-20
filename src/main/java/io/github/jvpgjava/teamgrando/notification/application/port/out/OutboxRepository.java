package io.github.jvpgjava.teamgrando.notification.application.port.out;

import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxMessage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxRepository {

    void insert(OutboxMessage message);

    Optional<OutboxMessage> findByEventId(UUID eventId);

    List<OutboxMessage> claimAvailableBatch(
            String leaseOwner, Instant now, Instant leaseExpiresAt, int batchSize);

    void update(OutboxMessage message);
}
