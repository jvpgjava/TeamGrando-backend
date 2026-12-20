package io.github.jvpgjava.teamgrando.notification.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface InboxRepository {

    boolean tryClaim(String consumerName, UUID eventId, Instant processedAt);
}
