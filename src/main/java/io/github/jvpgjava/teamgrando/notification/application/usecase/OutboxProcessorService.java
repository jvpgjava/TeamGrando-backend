package io.github.jvpgjava.teamgrando.notification.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.DomainEventHandler;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.notification.application.OutboxPolicySettings;
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import io.github.jvpgjava.teamgrando.notification.application.port.out.InboxRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.OutboxRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.PayloadCodecPort;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationType;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxMessage;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class OutboxProcessorService implements OutboxPublisherPort, OutboxProcessingUseCase {

    public static final String NOTIFICATION_CONSUMER = "notification.default";

    private final OutboxRepository outboxRepository;
    private final InboxRepository inboxRepository;
    private final PayloadCodecPort payloadCodec;
    private final NotificationService notificationService;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final OutboxPolicySettings settings;
    private final List<DomainEventHandler> extraHandlers;

    public OutboxProcessorService(
            OutboxRepository outboxRepository,
            InboxRepository inboxRepository,
            PayloadCodecPort payloadCodec,
            NotificationService notificationService,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            OutboxPolicySettings settings) {
        this(
                outboxRepository,
                inboxRepository,
                payloadCodec,
                notificationService,
                auditUseCase,
                transactionPort,
                timeProvider,
                settings,
                List.of());
    }

    public OutboxProcessorService(
            OutboxRepository outboxRepository,
            InboxRepository inboxRepository,
            PayloadCodecPort payloadCodec,
            NotificationService notificationService,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            OutboxPolicySettings settings,
            List<DomainEventHandler> extraHandlers) {
        this.outboxRepository = outboxRepository;
        this.inboxRepository = inboxRepository;
        this.payloadCodec = payloadCodec;
        this.notificationService = notificationService;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
        this.extraHandlers = extraHandlers != null ? List.copyOf(extraHandlers) : List.of();
    }

    @Override
    public void publish(DomainEventEnvelope event) {
        Instant now = timeProvider.now();
        OutboxMessage message =
                new OutboxMessage(
                        event.eventId(),
                        event.type(),
                        event.schemaVersion(),
                        event.aggregateId(),
                        event.traceId(),
                        payloadCodec.encode(event.payload()),
                        OutboxStatus.PENDING,
                        0,
                        settings.maxAttempts(),
                        now,
                        null,
                        null,
                        null,
                        event.occurredAt(),
                        null);
        outboxRepository.insert(message);
    }

    @Override
    public int processPendingBatch(String workerId) {
        Instant now = timeProvider.now();
        Instant leaseExpiresAt = now.plus(settings.leaseDuration());
        List<OutboxMessage> claimed =
                transactionPort.executeInTransaction(() ->
                        outboxRepository.claimAvailableBatch(
                                workerId, now, leaseExpiresAt, settings.batchSize()));

        int processedCount = 0;
        for (OutboxMessage message : claimed) {
            if (processSingle(message)) {
                processedCount++;
            }
        }
        return processedCount;
    }

    @Override
    public void redriveDeadLetter(UUID eventId, UUID actorId, String traceId) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            OutboxMessage message =
                    outboxRepository
                            .findByEventId(eventId)
                            .orElseThrow(() ->
                                    new ApplicationException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Evento outbox não encontrado."));
            message.redrive(now);
            outboxRepository.update(message);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            actorId,
                            "OUTBOX_DLQ_REDRIVE",
                            "OUTBOX_EVENT",
                            eventId.toString(),
                            AuditOutcome.SUCCESS,
                            message.eventType(),
                            traceId));
        });
    }

    private boolean processSingle(OutboxMessage message) {
        Instant now = timeProvider.now();
        try {
            transactionPort.runInTransaction(() -> {
                boolean claimedInbox =
                        inboxRepository.tryClaim(NOTIFICATION_CONSUMER, message.eventId(), now);
                if (claimedInbox) {
                    dispatchNotificationEvent(message);
                }
                message.markProcessed(now);
                outboxRepository.update(message);
            });
            return true;
        } catch (RuntimeException ex) {
            transactionPort.runInTransaction(() -> {
                message.recordFailure(ex.getClass().getSimpleName(), now, settings.baseBackoff());
                outboxRepository.update(message);
                if (message.status() == OutboxStatus.DEAD_LETTER) {
                    auditUseCase.record(
                            new RecordAuditUseCase.RecordAuditCommand(
                                    null,
                                    "OUTBOX_MOVED_TO_DLQ",
                                    "OUTBOX_EVENT",
                                    message.eventId().toString(),
                                    AuditOutcome.FAILURE,
                                    message.eventType(),
                                    message.traceId()));
                }
            });
            return false;
        }
    }

    private void dispatchNotificationEvent(OutboxMessage message) {
        Map<String, String> payload = payloadCodec.decode(message.payloadJson());
        switch (message.eventType()) {
            case "AssetReady.v1" -> {
                UUID ownerId = requireUuid(payload, "ownerId");
                UUID assetId = requireUuid(payload, "assetId");
                notificationService.deliverEventNotification(
                        ownerId,
                        NotificationType.ASSET_READY,
                        assetId,
                        "Arquivo validado e disponível",
                        "Seu envio de mídia foi verificado e está disponível.",
                        message.eventId());
            }
            case "AssetRejected.v1" -> {
                UUID ownerId = requireUuid(payload, "ownerId");
                UUID assetId = requireUuid(payload, "assetId");
                notificationService.deliverEventNotification(
                        ownerId,
                        NotificationType.ASSET_REJECTED,
                        assetId,
                        "Arquivo recusado na verificação",
                        "O arquivo enviado não passou na verificação de segurança.",
                        message.eventId());
            }
            case "AccountActivated.v1" -> {
                UUID accountId = requireUuid(payload, "accountId");
                notificationService.deliverEventNotification(
                        accountId,
                        NotificationType.ACCOUNT_ACTIVATED,
                        accountId,
                        "Conta ativada",
                        "Bem-vindo ao Team Grando. Sua conta foi ativada com sucesso.",
                        message.eventId());
            }
            case "LedgerReversed.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID reversalId = requireUuid(payload, "reversalEntryId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.ECONOMY_REVERSAL,
                        reversalId,
                        "Ajuste auditado na sua conta",
                        "Um lançamento de XP/Grando Coins foi revertido conforme auditoria.",
                        message.eventId());
            }
            case "HabitApproved.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID checkinId = requireUuid(payload, "checkinId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.HABIT_REVIEWED,
                        checkinId,
                        "Check-in de hábito aprovado",
                        "Seu registro de hábito foi aprovado.",
                        message.eventId());
            }
            case "HabitRejected.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID checkinId = requireUuid(payload, "checkinId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.HABIT_REVIEWED,
                        checkinId,
                        "Check-in de hábito não aprovado",
                        "Seu registro de hábito não foi aprovado. Você pode abrir recurso pelo"
                                + " app.",
                        message.eventId());
            }
            case "HabitRevoked.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID checkinId = requireUuid(payload, "checkinId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.HABIT_REVIEWED,
                        checkinId,
                        "Aprovação de hábito revogada",
                        "A aprovação anterior foi revogada após revisão. Você pode abrir recurso.",
                        message.eventId());
            }
            case "HabitAppealResolved.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID appealId = requireUuid(payload, "appealId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.HABIT_APPEAL_RESOLVED,
                        appealId,
                        "Decisão do seu recurso de hábito",
                        "Seu recurso foi analisado e possui uma decisão disponível.",
                        message.eventId());
            }
            case "SeasonClosed.v1" -> {
                String studentRaw = payload.get("studentId");
                if (studentRaw != null && !studentRaw.isBlank()) {
                    UUID studentId = UUID.fromString(studentRaw);
                    UUID seasonId = requireUuid(payload, "seasonId");
                    notificationService.deliverEventNotification(
                            studentId,
                            NotificationType.SEASON_CLOSED,
                            seasonId,
                            "Temporada encerrada",
                            "O resultado final da temporada foi consolidado e está disponível.",
                            message.eventId());
                }
            }
            case "RedemptionReserved.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID redemptionId = requireUuid(payload, "redemptionId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.REDEMPTION_UPDATED,
                        redemptionId,
                        "Resgate reservado",
                        "Seu pedido de resgate foi reservado e aguarda validação.",
                        message.eventId());
            }
            case "RedemptionFulfilled.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID redemptionId = requireUuid(payload, "redemptionId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.REDEMPTION_UPDATED,
                        redemptionId,
                        "Resgate concluído",
                        "Seu resgate foi concluído. Consulte o comprovante no app.",
                        message.eventId());
            }
            case "RedemptionCancelled.v1" -> {
                UUID studentId = requireUuid(payload, "studentId");
                UUID redemptionId = requireUuid(payload, "redemptionId");
                notificationService.deliverEventNotification(
                        studentId,
                        NotificationType.REDEMPTION_UPDATED,
                        redemptionId,
                        "Resgate cancelado ou recusado",
                        "As Grando Coins reservadas foram devolvidas ao seu saldo disponível.",
                        message.eventId());
            }
            default -> {
                // Handled by domain-specific handlers below if registered.
            }
        }
        if (!extraHandlers.isEmpty()) {
            DomainEventEnvelope envelope =
                    new DomainEventEnvelope(
                            message.eventId(),
                            message.eventType(),
                            message.schemaVersion(),
                            message.aggregateId(),
                            message.createdAt(),
                            message.traceId(),
                            payload);
            for (DomainEventHandler handler : extraHandlers) {
                handler.handle(envelope);
            }
        }
    }

    private static UUID requireUuid(Map<String, String> payload, String key) {
        String raw = payload.get(key);
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Missing required event payload field: " + key);
        }
        return UUID.fromString(raw);
    }
}
