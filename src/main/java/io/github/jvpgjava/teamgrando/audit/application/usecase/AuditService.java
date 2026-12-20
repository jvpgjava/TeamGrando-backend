package io.github.jvpgjava.teamgrando.audit.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.QueryAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.application.port.out.AuditRepository;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public final class AuditService implements RecordAuditUseCase, QueryAuditUseCase {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private final AuditRepository auditRepository;
    private final TimeProvider timeProvider;

    public AuditService(AuditRepository auditRepository, TimeProvider timeProvider) {
        this.auditRepository = auditRepository;
        this.timeProvider = timeProvider;
    }

    @Override
    public void record(RecordAuditCommand command) {
        AuditRecord record =
                new AuditRecord(
                        UUID.randomUUID(),
                        command.actorAccountId(),
                        command.action(),
                        command.targetType(),
                        command.targetId(),
                        command.outcome(),
                        command.reason(),
                        command.traceId(),
                        timeProvider.now());
        auditRepository.append(record);
    }

    @Override
    public AuditPageResult list(QueryAuditCommand command) {
        if (command.actorRoles() == null || !command.actorRoles().contains("OWNER")) {
            throw new ApplicationException(
                    ErrorCode.FORBIDDEN, "Consulta de auditoria restrita ao proprietário (OWNER).");
        }
        if (command.mfaEnrollmentRequired()) {
            throw new ApplicationException(
                    ErrorCode.MFA_REQUIRED,
                    "Ative e verifique o MFA antes de consultar a trilha de auditoria.");
        }
        if (command.from() != null
                && command.to() != null
                && command.to().isBefore(command.from())) {
            throw new ApplicationException(
                    ErrorCode.VALIDATION_ERROR,
                    "Parâmetro 'to' deve ser posterior ou igual a 'from'.");
        }

        int effectiveLimit =
                command.limit() <= 0 ? DEFAULT_LIMIT : Math.min(command.limit(), MAX_LIMIT);
        CursorKey cursor = decodeCursor(command.cursor());

        List<AuditRecord> fetched =
                auditRepository.findPage(
                        command.filterActorId(),
                        command.filterAction() != null && !command.filterAction().isBlank()
                                ? command.filterAction().trim()
                                : null,
                        command.from(),
                        command.to(),
                        cursor != null ? cursor.occurredAt() : null,
                        cursor != null ? cursor.id() : null,
                        effectiveLimit + 1);

        boolean hasMore = fetched.size() > effectiveLimit;
        List<AuditRecord> items = hasMore ? fetched.subList(0, effectiveLimit) : fetched;
        String nextCursor = hasMore && !items.isEmpty() ? encodeCursor(items.getLast()) : null;
        return new AuditPageResult(items, nextCursor, hasMore);
    }

    private static String encodeCursor(AuditRecord record) {
        String raw = record.occurredAt().toEpochMilli() + ":" + record.id();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static CursorKey decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded =
                    new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = decoded.split(":", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new CursorKey(
                    Instant.ofEpochMilli(Long.parseLong(parts[0])), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException ex) {
            throw new ApplicationException(
                    ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record CursorKey(Instant occurredAt, UUID id) {}
}
