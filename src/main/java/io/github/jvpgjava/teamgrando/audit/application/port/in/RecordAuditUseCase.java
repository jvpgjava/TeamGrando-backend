package io.github.jvpgjava.teamgrando.audit.application.port.in;

import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import java.util.UUID;

public interface RecordAuditUseCase {

    void record(RecordAuditCommand command);

    record RecordAuditCommand(
            UUID actorAccountId,
            String action,
            String targetType,
            String targetId,
            AuditOutcome outcome,
            String reason,
            String traceId) {}
}
