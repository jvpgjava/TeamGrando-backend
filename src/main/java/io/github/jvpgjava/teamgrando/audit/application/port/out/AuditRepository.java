package io.github.jvpgjava.teamgrando.audit.application.port.out;

import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditRepository {

    void append(AuditRecord record);

    List<AuditRecord> findPage(
            UUID actorId,
            String action,
            Instant from,
            Instant to,
            Instant cursorOccurredAt,
            UUID cursorId,
            int limitPlusOne);
}
