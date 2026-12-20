package io.github.jvpgjava.teamgrando.media.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.media.application.MediaPolicySettings;
import io.github.jvpgjava.teamgrando.media.application.port.in.MediaAssetUseCase;
import io.github.jvpgjava.teamgrando.media.application.port.out.AssetGrantRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.ImageMetadataStripperPort;
import io.github.jvpgjava.teamgrando.media.application.port.out.MalwareScannerPort;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.PrivateStoragePort;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrant;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrantScope;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import io.github.jvpgjava.teamgrando.media.domain.service.MagicBytesValidator;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class MediaAssetService implements MediaAssetUseCase {

    private final MediaAssetRepository assetRepository;
    private final AssetGrantRepository grantRepository;
    private final PrivateStoragePort storagePort;
    private final MalwareScannerPort scannerPort;
    private final ImageMetadataStripperPort metadataStripper;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final MediaPolicySettings settings;

    public MediaAssetService(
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
        this.assetRepository = assetRepository;
        this.grantRepository = grantRepository;
        this.storagePort = storagePort;
        this.scannerPort = scannerPort;
        this.metadataStripper = metadataStripper;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
    }

    @Override
    public UploadResult upload(UploadCommand command) {
        if (command.idempotencyKey() == null) {
            throw new MediaException(
                    ErrorCode.VALIDATION_ERROR, "Cabeçalho Idempotency-Key (UUID) é obrigatório.");
        }
        if (command.kind() == null) {
            throw new MediaException(
                    ErrorCode.VALIDATION_ERROR, "Tipo do ativo (kind) é obrigatório.");
        }
        MagicBytesValidator.validateSafeFilename(command.originalFilename());
        byte[] raw = command.content();
        if (raw == null || raw.length == 0) {
            throw new MediaException(ErrorCode.VALIDATION_ERROR, "Arquivo vazio não é permitido.");
        }
        long maxKindBytes = settings.maxBytesFor(command.kind());
        if (raw.length > maxKindBytes) {
            throw new MediaException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    "Arquivo excede o tamanho máximo permitido para " + command.kind() + ".");
        }

        String detectedMime =
                MagicBytesValidator.detectAndValidateMime(
                        raw, command.declaredMimeType(), command.kind());
        byte[] sanitizedBytes =
                command.kind().isImage() ? metadataStripper.stripMetadata(raw, detectedMime) : raw;
        if (sanitizedBytes.length > maxKindBytes) {
            throw new MediaException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    "Arquivo processado excede o tamanho máximo permitido.");
        }

        String sha256 = sha256Hex(sanitizedBytes);
        Optional<MediaAsset> existing =
                assetRepository.findByOwnerAndIdempotencyKey(
                        command.actorId(), command.idempotencyKey());
        if (existing.isPresent()) {
            MediaAsset found = existing.get();
            if (!found.sha256().equals(sha256) || found.kind() != command.kind()) {
                throw new MediaException(
                        ErrorCode.IDEMPOTENCY_CONFLICT,
                        "Idempotency-Key já utilizada com outro arquivo.");
            }
            return new UploadResult(toMetadata(found), true);
        }

        long currentUsage = assetRepository.sumActiveBytesByOwner(command.actorId());
        if (currentUsage + sanitizedBytes.length > settings.userQuotaBytes()) {
            throw new MediaException(
                    ErrorCode.PAYLOAD_TOO_LARGE, "Cota de armazenamento do usuário excedida.");
        }

        Instant now = timeProvider.now();
        UUID assetId = UUID.randomUUID();
        String storageKey = buildStorageKey(command.kind(), assetId, now);
        storagePort.putQuarantine(storageKey, sanitizedBytes);

        MediaAsset quarantined =
                transactionPort.executeInTransaction(() -> {
                    MediaAsset created =
                            MediaAsset.createQuarantined(
                                    assetId,
                                    command.actorId(),
                                    command.kind(),
                                    storageKey,
                                    detectedMime,
                                    sanitizedBytes.length,
                                    sha256,
                                    command.visibility() != null
                                            ? command.visibility()
                                            : AssetVisibility.PRIVATE,
                                    command.idempotencyKey(),
                                    now);
                    return assetRepository.save(created);
                });

        MalwareScannerPort.ScanResult scanResult = scannerPort.scan(sanitizedBytes, detectedMime);

        MediaAsset finalAsset =
                transactionPort.executeInTransaction(() -> {
                    Instant scanDoneAt = timeProvider.now();
                    if (scanResult.verdict() == MalwareScannerPort.Verdict.CLEAN) {
                        storagePort.promoteToReady(storageKey);
                        quarantined.markReady(scanDoneAt);
                        MediaAsset saved = assetRepository.save(quarantined);
                        outboxPublisher.publish(
                                new DomainEventEnvelope(
                                        UUID.randomUUID(),
                                        "AssetReady.v1",
                                        1,
                                        saved.id(),
                                        scanDoneAt,
                                        command.traceId(),
                                        Map.of(
                                                "assetId", saved.id().toString(),
                                                "ownerId", saved.ownerId().toString(),
                                                "kind", saved.kind().name())));
                        recordAudit(
                                command.actorId(),
                                "MEDIA_ASSET_READY",
                                saved.id().toString(),
                                AuditOutcome.SUCCESS,
                                saved.kind().name(),
                                command.traceId());
                        return saved;
                    }
                    if (scanResult.verdict() == MalwareScannerPort.Verdict.INFECTED) {
                        storagePort.deleteFromQuarantine(storageKey);
                        quarantined.markRejected(scanResult.reason(), scanDoneAt);
                        MediaAsset saved = assetRepository.save(quarantined);
                        outboxPublisher.publish(
                                new DomainEventEnvelope(
                                        UUID.randomUUID(),
                                        "AssetRejected.v1",
                                        1,
                                        saved.id(),
                                        scanDoneAt,
                                        command.traceId(),
                                        Map.of(
                                                "assetId", saved.id().toString(),
                                                "ownerId", saved.ownerId().toString(),
                                                "reason", "SECURITY_SCAN_REJECTED")));
                        recordAudit(
                                command.actorId(),
                                "MEDIA_ASSET_REJECTED",
                                saved.id().toString(),
                                AuditOutcome.DENIED,
                                scanResult.reason(),
                                command.traceId());
                        return saved;
                    }

                    // Fail-closed: scanner error keeps file quarantined and inaccessible.
                    recordAudit(
                            command.actorId(),
                            "MEDIA_SCAN_FAILED",
                            quarantined.id().toString(),
                            AuditOutcome.FAILURE,
                            scanResult.reason(),
                            command.traceId());
                    return quarantined;
                });

        return new UploadResult(toMetadata(finalAsset), false);
    }

    @Override
    public AssetMetadataResult getMetadata(
            UUID actorId, Set<String> actorRoles, boolean mfaEnrollmentRequired, UUID assetId) {
        MediaAsset asset = loadAuthorizedAsset(actorId, actorRoles, mfaEnrollmentRequired, assetId);
        return toMetadata(asset);
    }

    @Override
    public AssetDownloadResult openDownload(DownloadCommand command) {
        MediaAsset asset =
                loadAuthorizedAsset(
                        command.actorId(),
                        command.actorRoles(),
                        command.mfaEnrollmentRequired(),
                        command.assetId());

        if (!asset.isDownloadable()) {
            throw new MediaException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Ativo indisponível para download.");
        }

        long totalSize = asset.sizeBytes();
        boolean partial = command.rangeStart() != null || command.rangeEnd() != null;
        long start = command.rangeStart() != null ? command.rangeStart() : 0L;
        long end = command.rangeEnd() != null ? command.rangeEnd() : totalSize - 1;

        if (start < 0 || start >= totalSize || end < start) {
            throw new MediaException(
                    ErrorCode.REQUESTED_RANGE_NOT_SATISFIABLE,
                    "Intervalo de bytes solicitado fora dos limites do arquivo.");
        }
        if (end >= totalSize) {
            end = totalSize - 1;
        }

        long length = (end - start) + 1;
        InputStream stream = storagePort.openReadyRange(asset.storageKey(), start, length);
        return new AssetDownloadResult(
                asset.id(), asset.mimeType(), totalSize, start, end, partial, stream);
    }

    @Override
    public void deleteAsset(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            String traceId) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            MediaAsset asset =
                    assetRepository
                            .findById(assetId)
                            .orElseThrow(() ->
                                    new MediaException(
                                            ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado."));
            if (!isOwnerOrVerifiedAdmin(
                    actorId, actorRoles, mfaEnrollmentRequired, asset.ownerId())) {
                throw new MediaException(ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado.");
            }
            Instant retentionUntil = now.plus(settings.retentionPeriod());
            asset.markDeleted(retentionUntil, now);
            assetRepository.save(asset);
            storagePort.deleteFromQuarantine(asset.storageKey());
            storagePort.deleteFromReady(asset.storageKey());
            recordAudit(
                    actorId,
                    "MEDIA_ASSET_DELETED",
                    asset.id().toString(),
                    AuditOutcome.SUCCESS,
                    "retention_until=" + retentionUntil,
                    traceId);
        });
    }

    @Override
    public void grantReadAccess(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            UUID subjectId,
            String traceId) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            MediaAsset asset =
                    assetRepository
                            .findById(assetId)
                            .orElseThrow(() ->
                                    new MediaException(
                                            ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado."));
            if (!isOwnerOrVerifiedAdmin(
                    actorId, actorRoles, mfaEnrollmentRequired, asset.ownerId())) {
                throw new MediaException(ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado.");
            }
            if (!grantRepository.hasActiveGrant(assetId, subjectId, AssetGrantScope.READ)) {
                grantRepository.save(
                        new AssetGrant(
                                UUID.randomUUID(),
                                assetId,
                                subjectId,
                                AssetGrantScope.READ,
                                actorId,
                                now,
                                null));
            }
            recordAudit(
                    actorId,
                    "MEDIA_GRANT_ADDED",
                    assetId.toString(),
                    AuditOutcome.SUCCESS,
                    "subject=" + subjectId,
                    traceId);
        });
    }

    @Override
    public void revokeReadAccess(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            UUID subjectId,
            String traceId) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            MediaAsset asset =
                    assetRepository
                            .findById(assetId)
                            .orElseThrow(() ->
                                    new MediaException(
                                            ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado."));
            if (!isOwnerOrVerifiedAdmin(
                    actorId, actorRoles, mfaEnrollmentRequired, asset.ownerId())) {
                throw new MediaException(ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado.");
            }
            grantRepository.revoke(assetId, subjectId, AssetGrantScope.READ, now);
            recordAudit(
                    actorId,
                    "MEDIA_GRANT_REVOKED",
                    assetId.toString(),
                    AuditOutcome.SUCCESS,
                    "subject=" + subjectId,
                    traceId);
        });
    }

    private MediaAsset loadAuthorizedAsset(
            UUID actorId, Set<String> actorRoles, boolean mfaEnrollmentRequired, UUID assetId) {
        MediaAsset asset =
                assetRepository
                        .findById(assetId)
                        .orElseThrow(() ->
                                new MediaException(
                                        ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado."));
        boolean authorized =
                isOwnerOrVerifiedAdmin(actorId, actorRoles, mfaEnrollmentRequired, asset.ownerId())
                        || grantRepository.hasActiveGrant(
                                asset.id(), actorId, AssetGrantScope.READ);
        if (!authorized) {
            throw new MediaException(ErrorCode.RESOURCE_NOT_FOUND, "Ativo não encontrado.");
        }
        return asset;
    }

    private static boolean isOwnerOrVerifiedAdmin(
            UUID actorId, Set<String> actorRoles, boolean mfaEnrollmentRequired, UUID ownerId) {
        if (actorId != null && actorId.equals(ownerId)) {
            return true;
        }
        return actorRoles != null && actorRoles.contains("OWNER") && !mfaEnrollmentRequired;
    }

    private static String buildStorageKey(AssetKind kind, UUID assetId, Instant now) {
        ZonedDateTime utc = now.atZone(ZoneOffset.UTC);
        return String.format(
                Locale.ROOT,
                "%s/%04d/%02d/%s",
                kind.name().toLowerCase(Locale.ROOT),
                utc.getYear(),
                utc.getMonthValue(),
                assetId);
    }

    private static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static AssetMetadataResult toMetadata(MediaAsset asset) {
        return new AssetMetadataResult(
                asset.id(),
                asset.ownerId(),
                asset.kind(),
                asset.status(),
                asset.visibility(),
                asset.mimeType(),
                asset.sizeBytes(),
                asset.sha256(),
                asset.rejectionReason(),
                asset.createdAt(),
                asset.retentionUntil());
    }

    private void recordAudit(
            UUID actorId,
            String action,
            String targetId,
            AuditOutcome outcome,
            String reason,
            String traceId) {
        auditUseCase.record(
                new RecordAuditUseCase.RecordAuditCommand(
                        actorId, action, "MEDIA_ASSET", targetId, outcome, reason, traceId));
    }
}
