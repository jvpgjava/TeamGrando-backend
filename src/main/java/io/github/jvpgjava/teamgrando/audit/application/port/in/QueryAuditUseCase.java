package io.github.jvpgjava.teamgrando.audit.application.port.in;

import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface QueryAuditUseCase {

    AuditPageResult list(QueryAuditCommand command);

    record QueryAuditCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID filterActorId,
            String filterAction,
            Instant from,
            Instant to,
            String cursor,
            int limit) {}

    record AuditPageResult(List<AuditRecord> items, String nextCursor, boolean hasMore) {}
}
