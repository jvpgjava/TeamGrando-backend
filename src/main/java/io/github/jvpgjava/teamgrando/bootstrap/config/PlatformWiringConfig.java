package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.application.port.out.AuditRepository;
import io.github.jvpgjava.teamgrando.audit.application.usecase.AuditService;
import io.github.jvpgjava.teamgrando.common.event.DomainEventHandler;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.media.adapter.out.scanner.BasicSignatureScannerAdapter;
import io.github.jvpgjava.teamgrando.media.adapter.out.scanner.ClamAvSocketScannerAdapter;
import io.github.jvpgjava.teamgrando.media.adapter.out.storage.LocalFilesystemStorageAdapter;
import io.github.jvpgjava.teamgrando.media.application.MediaPolicySettings;
import io.github.jvpgjava.teamgrando.media.application.port.in.MediaAssetUseCase;
import io.github.jvpgjava.teamgrando.media.application.port.out.AssetGrantRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.ImageMetadataStripperPort;
import io.github.jvpgjava.teamgrando.media.application.port.out.MalwareScannerPort;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.PrivateStoragePort;
import io.github.jvpgjava.teamgrando.media.application.usecase.MediaAssetService;
import io.github.jvpgjava.teamgrando.notification.application.OutboxPolicySettings;
import io.github.jvpgjava.teamgrando.notification.application.port.out.EmailPort;
import io.github.jvpgjava.teamgrando.notification.application.port.out.InboxRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationPreferenceRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.OutboxRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.PayloadCodecPort;
import io.github.jvpgjava.teamgrando.notification.application.usecase.NotificationService;
import io.github.jvpgjava.teamgrando.notification.application.usecase.OutboxProcessorService;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxMessage;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxStatus;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties({MediaProperties.class, OutboxProperties.class})
public class PlatformWiringConfig {

    @Bean
    public AuditService auditService(AuditRepository auditRepository, TimeProvider timeProvider) {
        return new AuditService(auditRepository, timeProvider);
    }

    @Bean
    public OutboxPolicySettings outboxPolicySettings(OutboxProperties props) {
        return new OutboxPolicySettings(
                props.batchSize(), props.leaseDuration(), props.maxAttempts(), props.baseBackoff());
    }

    @Bean
    public NotificationService notificationService(
            NotificationRepository notificationRepository,
            NotificationPreferenceRepository preferenceRepository,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new NotificationService(
                notificationRepository, preferenceRepository, transactionPort, timeProvider);
    }

    @Bean
    @Primary
    public OutboxPublisherPort outboxPublisherPort(
            OutboxRepository outboxRepository,
            PayloadCodecPort payloadCodec,
            TimeProvider timeProvider,
            OutboxPolicySettings settings) {
        return event -> {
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
        };
    }

    @Bean
    public OutboxProcessorService outboxProcessorService(
            OutboxRepository outboxRepository,
            InboxRepository inboxRepository,
            PayloadCodecPort payloadCodec,
            NotificationService notificationService,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            OutboxPolicySettings settings,
            List<DomainEventHandler> extraHandlers) {
        return new OutboxProcessorService(
                outboxRepository,
                inboxRepository,
                payloadCodec,
                notificationService,
                auditUseCase,
                transactionPort,
                timeProvider,
                settings,
                extraHandlers);
    }

    @Bean
    public MediaPolicySettings mediaPolicySettings(MediaProperties props) {
        return new MediaPolicySettings(
                props.maxImageBytes(),
                props.maxDocumentBytes(),
                props.maxVideoBytes(),
                props.userQuotaBytes(),
                Duration.ofDays(props.retentionDays()));
    }

    @Bean
    public PrivateStoragePort privateStoragePort(MediaProperties props) {
        String root =
                props.root() != null && !props.root().isBlank()
                        ? props.root()
                        : Path.of(System.getProperty("java.io.tmpdir"), "teamgrando-media")
                                .toString();
        return new LocalFilesystemStorageAdapter(Path.of(root));
    }

    @Bean
    public MalwareScannerPort malwareScannerPort(MediaProperties props) {
        if (props.scanner() != null && "clamav".equalsIgnoreCase(props.scanner().mode())) {
            return new ClamAvSocketScannerAdapter(
                    props.scanner().clamavHost(),
                    props.scanner().clamavPort(),
                    props.scanner().timeoutMs());
        }
        return new BasicSignatureScannerAdapter();
    }

    @Bean
    public MediaAssetUseCase mediaAssetUseCase(
            MediaAssetRepository assetRepository,
            AssetGrantRepository grantRepository,
            PrivateStoragePort storagePort,
            MalwareScannerPort scannerPort,
            ImageMetadataStripperPort metadataStripper,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            MediaPolicySettings settings) {
        return new MediaAssetService(
                assetRepository,
                grantRepository,
                storagePort,
                scannerPort,
                metadataStripper,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider,
                settings);
    }

    @Bean
    public IdentityNotificationPort emailBackedIdentityNotificationPort(EmailPort emailPort) {
        return new IdentityNotificationPort() {
            @Override
            public void sendInvitation(
                    EmailAddress email,
                    String displayName,
                    UUID invitationId,
                    String rawToken,
                    Instant expiresAt) {
                emailPort.send(
                        new EmailPort.EmailMessage(
                                email.value(),
                                "identity.invitation",
                                "Convite de acesso ao Team Grando",
                                "Use o token único enviado para ativar sua conta antes de "
                                        + expiresAt
                                        + ".",
                                "invite-" + invitationId,
                                invitationId.toString()));
            }

            @Override
            public void sendPasswordReset(
                    EmailAddress email, String displayName, String rawToken, Instant expiresAt) {
                emailPort.send(
                        new EmailPort.EmailMessage(
                                email.value(),
                                "identity.password_reset",
                                "Redefinição de senha Team Grando",
                                "Solicitação de redefinição válida até " + expiresAt + ".",
                                "reset-" + UUID.randomUUID(),
                                "password-reset"));
            }
        };
    }
}
