package io.github.jvpgjava.teamgrando.notification.adapter.in.job;

import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "app.outbox.poll-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class OutboxSchedulerJob {

    private final OutboxProcessingUseCase outboxProcessingUseCase;
    private final String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);

    public OutboxSchedulerJob(OutboxProcessingUseCase outboxProcessingUseCase) {
        this.outboxProcessingUseCase = outboxProcessingUseCase;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:5000}")
    public void pollOutbox() {
        outboxProcessingUseCase.processPendingBatch(workerId);
    }
}
