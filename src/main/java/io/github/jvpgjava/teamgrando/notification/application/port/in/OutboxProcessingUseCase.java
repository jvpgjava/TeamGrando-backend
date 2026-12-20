package io.github.jvpgjava.teamgrando.notification.application.port.in;

import java.util.UUID;

public interface OutboxProcessingUseCase {

    int processPendingBatch(String workerId);

    void redriveDeadLetter(UUID eventId, UUID actorId, String traceId);
}
