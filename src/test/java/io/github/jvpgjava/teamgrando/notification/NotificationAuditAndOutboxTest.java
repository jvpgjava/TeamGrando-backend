package io.github.jvpgjava.teamgrando.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.QueryAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.application.port.out.AuditRepository;
import io.github.jvpgjava.teamgrando.audit.application.usecase.AuditService;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.notification.application.OutboxPolicySettings;
import io.github.jvpgjava.teamgrando.notification.application.port.in.NotificationUseCase;
import io.github.jvpgjava.teamgrando.notification.application.port.out.InboxRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationPreferenceRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.OutboxRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.PayloadCodecPort;
import io.github.jvpgjava.teamgrando.notification.application.usecase.NotificationService;
import io.github.jvpgjava.teamgrando.notification.application.usecase.OutboxProcessorService;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationItem;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationPreference;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationType;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxMessage;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class NotificationAuditAndOutboxTest {

    @Test
    void auditServiceRecordsAndPaginatesWithOwnerMfaCheck() {
        AtomicReference<Instant> clockRef =
                new AtomicReference<>(Instant.parse("2026-12-19T21:00:00Z"));
        InMemoryAuditRepo repo = new InMemoryAuditRepo();
        AuditService auditService = new AuditService(repo, clockRef::get);

        UUID owner = UUID.randomUUID();
        auditService.record(
                new RecordAuditUseCase.RecordAuditCommand(
                        owner,
                        "ACTION_A",
                        "ASSET",
                        "id-1",
                        AuditOutcome.SUCCESS,
                        "ok\r\nline",
                        "t1"));
        clockRef.set(clockRef.get().plusSeconds(10));
        auditService.record(
                new RecordAuditUseCase.RecordAuditCommand(
                        owner, "ACTION_B", "ASSET", "id-2", AuditOutcome.DENIED, "denied", "t2"));

        // Non-owner and MFA-pending owner denied
        assertThatThrownBy(() ->
                        auditService.list(
                                new QueryAuditUseCase.QueryAuditCommand(
                                        owner,
                                        Set.of("STUDENT"),
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        20)))
                .isInstanceOf(ApplicationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        auditService.list(
                                new QueryAuditUseCase.QueryAuditCommand(
                                        owner,
                                        Set.of("OWNER"),
                                        true,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        20)))
                .isInstanceOf(ApplicationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);
        assertThatThrownBy(() ->
                        auditService.list(
                                new QueryAuditUseCase.QueryAuditCommand(
                                        owner,
                                        Set.of("OWNER"),
                                        false,
                                        null,
                                        null,
                                        clockRef.get(),
                                        clockRef.get().minusSeconds(5),
                                        null,
                                        20)))
                .isInstanceOf(ApplicationException.class);
        assertThatThrownBy(() ->
                        auditService.list(
                                new QueryAuditUseCase.QueryAuditCommand(
                                        owner,
                                        Set.of("OWNER"),
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        "bad!",
                                        20)))
                .isInstanceOf(ApplicationException.class);

        QueryAuditUseCase.AuditPageResult page1 =
                auditService.list(
                        new QueryAuditUseCase.QueryAuditCommand(
                                owner, Set.of("OWNER"), false, owner, null, null, null, null, 1));
        assertThat(page1.items()).hasSize(1);
        assertThat(page1.hasMore()).isTrue();
        QueryAuditUseCase.AuditPageResult page2 =
                auditService.list(
                        new QueryAuditUseCase.QueryAuditCommand(
                                owner,
                                Set.of("OWNER"),
                                false,
                                owner,
                                null,
                                null,
                                null,
                                page1.nextCursor(),
                                10));
        assertThat(page2.items()).hasSize(1);
        assertThat(page2.hasMore()).isFalse();
    }

    @Test
    void outboxProcessorHandlesIdempotencyRetryDlqAndRedriveAndNotificationPrefs() {
        AtomicReference<Instant> clockRef =
                new AtomicReference<>(Instant.parse("2026-12-19T21:00:00Z"));
        TimeProvider clock = clockRef::get;
        InMemoryNotificationRepo notifRepo = new InMemoryNotificationRepo();
        InMemoryPrefRepo prefRepo = new InMemoryPrefRepo();
        InMemoryOutboxRepo outboxRepo = new InMemoryOutboxRepo();
        InMemoryInboxRepo inboxRepo = new InMemoryInboxRepo();
        InMemoryAuditRepo auditRepo = new InMemoryAuditRepo();
        TransactionPort tx =
                new TransactionPort() {
                    @Override
                    public <T> T executeInTransaction(Supplier<T> action) {
                        Set<String> inboxSnapshot = inboxRepo.snapshot();
                        try {
                            return action.get();
                        } catch (RuntimeException ex) {
                            inboxRepo.restore(inboxSnapshot);
                            throw ex;
                        }
                    }
                };
        AuditService auditService = new AuditService(auditRepo, clock);
        NotificationService notificationService =
                new NotificationService(notifRepo, prefRepo, tx, clock);

        PayloadCodecPort codec =
                new PayloadCodecPort() {
                    @Override
                    public String encode(Map<String, String> payload) {
                        StringBuilder sb = new StringBuilder();
                        payload.forEach((k, v) -> sb.append(k).append("=").append(v).append(";"));
                        return sb.toString();
                    }

                    @Override
                    public Map<String, String> decode(String raw) {
                        Map<String, String> map = new HashMap<>();
                        if (raw == null || raw.isBlank()) {
                            return map;
                        }
                        for (String part : raw.split(";")) {
                            if (part.contains("=")) {
                                String[] kv = part.split("=", 2);
                                map.put(kv[0], kv[1]);
                            }
                        }
                        return map;
                    }
                };

        OutboxProcessorService processor =
                new OutboxProcessorService(
                        outboxRepo,
                        inboxRepo,
                        codec,
                        notificationService,
                        auditService,
                        tx,
                        clock,
                        new OutboxPolicySettings(
                                10, Duration.ofSeconds(60), 2, Duration.ofSeconds(5)));

        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        UUID assetId = UUID.randomUUID();

        // Publish AccountActivated.v1, AssetReady.v1, AssetRejected.v1 and unknown event
        UUID event1 = UUID.randomUUID();
        processor.publish(
                new DomainEventEnvelope(
                        event1,
                        "AccountActivated.v1",
                        1,
                        userA,
                        clock.now(),
                        "t1",
                        Map.of("accountId", userA.toString())));
        processor.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "AssetReady.v1",
                        1,
                        assetId,
                        clock.now(),
                        "t2",
                        Map.of("ownerId", userA.toString(), "assetId", assetId.toString())));
        processor.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "AssetRejected.v1",
                        1,
                        assetId,
                        clock.now(),
                        "t3",
                        Map.of("ownerId", userA.toString(), "assetId", assetId.toString())));
        processor.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "FutureUnknown.v1",
                        1,
                        assetId,
                        clock.now(),
                        "t4",
                        Map.of()));

        assertThat(processor.processPendingBatch("worker-1")).isEqualTo(4);
        assertThat(
                        notificationService
                                .listMyNotifications(
                                        new NotificationUseCase.ListNotificationsQuery(
                                                userA, false, null, 10))
                                .items())
                .hasSize(3);

        // Duplicate event replay with same eventId does NOT duplicate notification
        outboxRepo.requeueForTest(event1, clock.now());
        assertThat(processor.processPendingBatch("worker-1")).isEqualTo(1);
        assertThat(
                        notificationService
                                .listMyNotifications(
                                        new NotificationUseCase.ListNotificationsQuery(
                                                userA, false, null, 10))
                                .items())
                .hasSize(3);

        // Mark as read + BOLA check
        NotificationItem first =
                notificationService
                        .listMyNotifications(
                                new NotificationUseCase.ListNotificationsQuery(
                                        userA, true, null, 1))
                        .items()
                        .getFirst();
        assertThatThrownBy(() -> notificationService.markAsRead(userB, first.id()))
                .isInstanceOf(ApplicationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertThat(notificationService.markAsRead(userA, first.id()).readAt()).isNotNull();

        // Preferences disable in-app non-security notifications while allowing SYSTEM_SECURITY
        NotificationPreference pref =
                notificationService.updateMyPreferences(
                        new NotificationUseCase.UpdatePreferencesCommand(userA, false, false));
        assertThat(pref.inAppEnabled()).isFalse();
        assertThat(
                        notificationService.deliverEventNotification(
                                userA,
                                NotificationType.ASSET_READY,
                                assetId,
                                "Ignored",
                                "Ignored",
                                UUID.randomUUID()))
                .isFalse();
        assertThat(
                        notificationService.deliverEventNotification(
                                userA,
                                NotificationType.SYSTEM_SECURITY,
                                userA,
                                "Security",
                                "Always delivered",
                                UUID.randomUUID()))
                .isTrue();

        // Poison message retries -> DEAD_LETTER -> redrive -> audit recorded
        UUID poisonId = UUID.randomUUID();
        processor.publish(
                new DomainEventEnvelope(
                        poisonId,
                        "AssetReady.v1",
                        1,
                        assetId,
                        clock.now(),
                        "t-poison",
                        Map.of("ownerId", "not-a-uuid")));

        assertThat(processor.processPendingBatch("worker-1")).isZero();
        assertThat(outboxRepo.findByEventId(poisonId).orElseThrow().status())
                .isEqualTo(OutboxStatus.PENDING);

        clockRef.set(clockRef.get().plusSeconds(10));
        assertThat(processor.processPendingBatch("worker-1")).isZero();
        assertThat(outboxRepo.findByEventId(poisonId).orElseThrow().status())
                .isEqualTo(OutboxStatus.DEAD_LETTER);

        // Redrive moves DEAD_LETTER back to PENDING preserving eventId
        processor.redriveDeadLetter(poisonId, userA, "t-redrive");
        assertThat(outboxRepo.findByEventId(poisonId).orElseThrow().status())
                .isEqualTo(OutboxStatus.PENDING);
        assertThatThrownBy(() -> processor.redriveDeadLetter(poisonId, userA, "t-redrive-2"))
                .isInstanceOf(ApplicationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(() -> processor.redriveDeadLetter(UUID.randomUUID(), userA, "t-missing"))
                .isInstanceOf(ApplicationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    private static final class InMemoryAuditRepo implements AuditRepository {
        private final List<AuditRecord> store = new ArrayList<>();

        @Override
        public void append(AuditRecord record) {
            store.add(record);
        }

        @Override
        public List<AuditRecord> findPage(
                UUID actorId,
                String action,
                Instant from,
                Instant to,
                Instant cursorOccurredAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.stream()
                    .filter(r -> actorId == null || actorId.equals(r.actorAccountId()))
                    .filter(r -> action == null || action.equals(r.action()))
                    .sorted(
                            Comparator.comparing(AuditRecord::occurredAt)
                                    .reversed()
                                    .thenComparing(AuditRecord::id, Comparator.reverseOrder()))
                    .filter(r ->
                            cursorOccurredAt == null
                                    || r.occurredAt().isBefore(cursorOccurredAt)
                                    || (r.occurredAt().equals(cursorOccurredAt)
                                            && r.id().compareTo(cursorId) < 0))
                    .limit(limitPlusOne)
                    .toList();
        }
    }

    private static final class InMemoryNotificationRepo implements NotificationRepository {
        private final Map<UUID, NotificationItem> store = new HashMap<>();

        @Override
        public Optional<NotificationItem> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<NotificationItem> findPageByRecipient(
                UUID recipientId,
                boolean unreadOnly,
                Instant cursorCreatedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(i -> i.recipientId().equals(recipientId))
                    .filter(i -> !unreadOnly || i.readAt() == null)
                    .sorted(
                            Comparator.comparing(NotificationItem::createdAt)
                                    .reversed()
                                    .thenComparing(NotificationItem::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public boolean insertIfAbsentBySourceEvent(NotificationItem item) {
            boolean exists =
                    item.sourceEventId() != null
                            && store.values().stream()
                                    .anyMatch(e ->
                                            e.recipientId().equals(item.recipientId())
                                                    && item.sourceEventId()
                                                            .equals(e.sourceEventId()));
            if (exists) {
                return false;
            }
            store.put(item.id(), item);
            return true;
        }

        @Override
        public NotificationItem save(NotificationItem item) {
            store.put(item.id(), item);
            return item;
        }
    }

    private static final class InMemoryPrefRepo implements NotificationPreferenceRepository {
        private final Map<UUID, NotificationPreference> store = new HashMap<>();

        @Override
        public Optional<NotificationPreference> findByAccountId(UUID accountId) {
            return Optional.ofNullable(store.get(accountId));
        }

        @Override
        public NotificationPreference save(NotificationPreference preference) {
            store.put(preference.accountId(), preference);
            return preference;
        }
    }

    private static final class InMemoryOutboxRepo implements OutboxRepository {
        private final Map<UUID, OutboxMessage> store = new HashMap<>();

        @Override
        public void insert(OutboxMessage message) {
            store.put(message.eventId(), message);
        }

        @Override
        public Optional<OutboxMessage> findByEventId(UUID eventId) {
            return Optional.ofNullable(store.get(eventId));
        }

        @Override
        public List<OutboxMessage> claimAvailableBatch(
                String leaseOwner, Instant now, Instant leaseExpiresAt, int batchSize) {
            return store.values().stream()
                    .filter(m ->
                            (m.status() == OutboxStatus.PENDING && !m.availableAt().isAfter(now))
                                    || (m.status() == OutboxStatus.PROCESSING
                                            && m.leaseExpiresAt() != null
                                            && !m.leaseExpiresAt().isAfter(now)))
                    .limit(batchSize)
                    .toList();
        }

        @Override
        public void update(OutboxMessage message) {
            store.put(message.eventId(), message);
        }

        void requeueForTest(UUID eventId, Instant now) {
            OutboxMessage existing = store.get(eventId);
            store.put(
                    eventId,
                    new OutboxMessage(
                            existing.eventId(),
                            existing.eventType(),
                            existing.schemaVersion(),
                            existing.aggregateId(),
                            existing.traceId(),
                            existing.payloadJson(),
                            OutboxStatus.PENDING,
                            0,
                            existing.maxAttempts(),
                            now,
                            null,
                            null,
                            null,
                            existing.createdAt(),
                            null));
        }
    }

    private static final class InMemoryInboxRepo implements InboxRepository {
        private final Set<String> keys = new HashSet<>();

        @Override
        public boolean tryClaim(String consumerName, UUID eventId, Instant processedAt) {
            return keys.add(consumerName + ":" + eventId);
        }

        Set<String> snapshot() {
            return new HashSet<>(keys);
        }

        void restore(Set<String> snapshot) {
            keys.clear();
            keys.addAll(snapshot);
        }
    }
}
