package io.github.jvpgjava.teamgrando.audit.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.audit.adapter.in.web.dto.v1.AuditEntryResponse;
import io.github.jvpgjava.teamgrando.audit.adapter.in.web.dto.v1.AuditPageResponse;
import io.github.jvpgjava.teamgrando.audit.application.port.in.QueryAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import org.springframework.stereotype.Component;

@Component
public class AuditHttpMapper {

    public AuditPageResponse toPageResponse(QueryAuditUseCase.AuditPageResult result) {
        return new AuditPageResponse(
                result.items().stream().map(AuditHttpMapper::toEntryResponse).toList(),
                result.nextCursor(),
                result.hasMore());
    }

    private static AuditEntryResponse toEntryResponse(AuditRecord record) {
        return new AuditEntryResponse(
                record.id(),
                record.actorAccountId(),
                record.action(),
                record.targetType(),
                record.targetId(),
                record.outcome().name(),
                record.reason(),
                record.traceId(),
                record.occurredAt());
    }
}
