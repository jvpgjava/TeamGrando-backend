package io.github.jvpgjava.teamgrando.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.media.adapter.out.metadata.JpegPngMetadataStripperAdapter;
import io.github.jvpgjava.teamgrando.media.adapter.out.scanner.BasicSignatureScannerAdapter;
import io.github.jvpgjava.teamgrando.media.adapter.out.scanner.ClamAvSocketScannerAdapter;
import io.github.jvpgjava.teamgrando.media.adapter.out.storage.LocalFilesystemStorageAdapter;
import io.github.jvpgjava.teamgrando.media.application.MediaPolicySettings;
import io.github.jvpgjava.teamgrando.media.application.port.in.MediaAssetUseCase;
import io.github.jvpgjava.teamgrando.media.application.port.out.AssetGrantRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.MalwareScannerPort;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.application.usecase.MediaAssetService;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrant;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrantScope;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetStatus;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import io.github.jvpgjava.teamgrando.media.domain.service.MagicBytesValidator;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MediaDomainAndApplicationTest {

    private static final Instant T0 = Instant.parse("2026-12-19T21:00:00Z");

    @TempDir Path tempDir;

    @Test
    void magicBytesValidatorAcceptsValidFormatsAndRejectsSpoofingAndDangerousPayloads() {
        byte[] jpeg = sampleJpegWithExif();
        byte[] png = samplePngWithMetadata();
        byte[] webp = "RIFF\0\0\0\0WEBPdata".getBytes(StandardCharsets.ISO_8859_1);
        byte[] pdf = "%PDF-1.7\nbody".getBytes(StandardCharsets.US_ASCII);
        byte[] mp4 = new byte[] {0, 0, 0, 20, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 1, 2, 3, 4};

        assertThat(
                        MagicBytesValidator.detectAndValidateMime(
                                jpeg, "image/jpeg; charset=binary", AssetKind.IMAGE_AVATAR))
                .isEqualTo("image/jpeg");
        assertThat(
                        MagicBytesValidator.detectAndValidateMime(
                                png, "application/octet-stream", AssetKind.IMAGE_EVIDENCE))
                .isEqualTo("image/png");
        assertThat(
                        MagicBytesValidator.detectAndValidateMime(
                                webp, "image/webp", AssetKind.IMAGE_AVATAR))
                .isEqualTo("image/webp");
        assertThat(
                        MagicBytesValidator.detectAndValidateMime(
                                pdf, "application/pdf", AssetKind.DOCUMENT_PDF))
                .isEqualTo("application/pdf");
        assertThat(
                        MagicBytesValidator.detectAndValidateMime(
                                mp4, "video/mp4", AssetKind.VIDEO_CLIP))
                .isEqualTo("video/mp4");

        // Spoofed MIME / wrong kind / SVG / HTML / ZIP / ELF / PE rejected
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                pdf, "image/jpeg", AssetKind.DOCUMENT_PDF))
                .isInstanceOf(MediaException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                pdf, "application/pdf", AssetKind.IMAGE_AVATAR))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                "<svg onload=alert(1)>".getBytes(),
                                "image/svg+xml",
                                AssetKind.IMAGE_AVATAR))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                "<html><body>xss</body></html>".getBytes(),
                                "image/jpeg",
                                AssetKind.IMAGE_AVATAR))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                new byte[] {'P', 'K', 3, 4, 0, 0},
                                "application/pdf",
                                AssetKind.DOCUMENT_PDF))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                new byte[] {0x7F, 'E', 'L', 'F', 1, 2},
                                "application/pdf",
                                AssetKind.DOCUMENT_PDF))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                new byte[] {'M', 'Z', 1, 2, 3, 4},
                                "application/pdf",
                                AssetKind.DOCUMENT_PDF))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                new byte[] {1, 2}, "image/jpeg", AssetKind.IMAGE_AVATAR))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        MagicBytesValidator.detectAndValidateMime(
                                new byte[] {9, 9, 9, 9, 9, 9},
                                "image/jpeg",
                                AssetKind.IMAGE_AVATAR))
                .isInstanceOf(MediaException.class);

        // Path traversal filenames rejected
        MagicBytesValidator.validateSafeFilename("photo.jpg");
        MagicBytesValidator.validateSafeFilename(null);
        assertThatThrownBy(() -> MagicBytesValidator.validateSafeFilename("../secret.jpg"))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() -> MagicBytesValidator.validateSafeFilename("dir/photo.jpg"))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() -> MagicBytesValidator.validateSafeFilename("dir\\photo.jpg"))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() -> MagicBytesValidator.validateSafeFilename("photo\0.jpg"))
                .isInstanceOf(MediaException.class);
    }

    @Test
    void metadataStripperRemovesExifAndPngTextChunks() {
        JpegPngMetadataStripperAdapter stripper = new JpegPngMetadataStripperAdapter();

        byte[] jpeg = sampleJpegWithExif();
        assertThat(new String(jpeg, StandardCharsets.ISO_8859_1)).contains("GPS_LAT_SECRET");
        byte[] strippedJpeg = stripper.stripMetadata(jpeg, "image/jpeg");
        assertThat(new String(strippedJpeg, StandardCharsets.ISO_8859_1))
                .doesNotContain("GPS_LAT_SECRET");
        assertThat(MagicBytesValidator.detectMimeFromMagicBytes(strippedJpeg))
                .isEqualTo("image/jpeg");

        byte[] png = samplePngWithMetadata();
        assertThat(new String(png, StandardCharsets.ISO_8859_1)).contains("CAMERA_SERIAL_123");
        byte[] strippedPng = stripper.stripMetadata(png, "image/png");
        assertThat(new String(strippedPng, StandardCharsets.ISO_8859_1))
                .doesNotContain("CAMERA_SERIAL_123");
        assertThat(MagicBytesValidator.detectMimeFromMagicBytes(strippedPng))
                .isEqualTo("image/png");
    }

    @Test
    void clamAvSocketScannerAdapterHandlesCleanInfectedAndFailure() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
                ExecutorService pool = Executors.newSingleThreadExecutor()) {
            int port = server.getLocalPort();
            AtomicReference<String> serverReply = new AtomicReference<>("stream: OK\0");

            pool.submit(() -> {
                for (int i = 0; i < 3; i++) {
                    try (Socket client = server.accept();
                            DataInputStream in = new DataInputStream(client.getInputStream())) {
                        byte[] header = new byte[10];
                        in.readFully(header);
                        while (true) {
                            int len = in.readInt();
                            if (len == 0) {
                                break;
                            }
                            in.readNBytes(len);
                        }
                        client.getOutputStream()
                                .write(serverReply.get().getBytes(StandardCharsets.US_ASCII));
                        client.getOutputStream().flush();
                    } catch (Exception ignored) {
                    }
                }
            });

            ClamAvSocketScannerAdapter adapter =
                    new ClamAvSocketScannerAdapter("127.0.0.1", port, 2000);
            assertThat(adapter.scan("hello".getBytes(), "application/pdf").verdict())
                    .isEqualTo(MalwareScannerPort.Verdict.CLEAN);

            serverReply.set("stream: Eicar-Test-Signature FOUND\0");
            assertThat(adapter.scan("hello".getBytes(), "application/pdf").verdict())
                    .isEqualTo(MalwareScannerPort.Verdict.INFECTED);

            serverReply.set("ERROR\0");
            assertThat(adapter.scan("hello".getBytes(), "application/pdf").verdict())
                    .isEqualTo(MalwareScannerPort.Verdict.SCANNER_ERROR);
        }

        // Closed port -> fail-closed SCANNER_ERROR
        ClamAvSocketScannerAdapter unreachable =
                new ClamAvSocketScannerAdapter("127.0.0.1", 1, 300);
        assertThat(unreachable.scan("hello".getBytes(), "application/pdf").verdict())
                .isEqualTo(MalwareScannerPort.Verdict.SCANNER_ERROR);
    }

    @Test
    void mediaAssetServiceEnforcesUploadScanAclRangeQuotaAndDelete() throws Exception {
        InMemoryAssetRepo assetRepo = new InMemoryAssetRepo();
        InMemoryGrantRepo grantRepo = new InMemoryGrantRepo();
        LocalFilesystemStorageAdapter storage = new LocalFilesystemStorageAdapter(tempDir);
        AtomicReference<MalwareScannerPort> scannerRef =
                new AtomicReference<>(new BasicSignatureScannerAdapter());
        List<DomainEventEnvelope> outbox = new ArrayList<>();
        List<RecordAuditUseCase.RecordAuditCommand> audits = new ArrayList<>();
        TimeProvider clock = () -> T0;
        TransactionPort tx =
                new TransactionPort() {
                    @Override
                    public <T> T executeInTransaction(Supplier<T> action) {
                        return action.get();
                    }
                };
        MediaPolicySettings settings =
                new MediaPolicySettings(1024, 2048, 4096, 1500, Duration.ofDays(30));

        MediaAssetService service =
                new MediaAssetService(
                        assetRepo,
                        grantRepo,
                        storage,
                        (c, m) -> scannerRef.get().scan(c, m),
                        new JpegPngMetadataStripperAdapter(),
                        outbox::add,
                        audits::add,
                        tx,
                        clock,
                        settings);

        UUID ownerA = UUID.randomUUID();
        UUID studentB = UUID.randomUUID();
        UUID adminOwner = UUID.randomUUID();

        // Storage traversal rejected directly
        assertThatThrownBy(() -> storage.putQuarantine("../escape", new byte[] {1}))
                .isInstanceOf(MediaException.class);

        // Missing idempotency / kind / empty / oversize rejected
        assertThatThrownBy(() ->
                        service.upload(
                                new MediaAssetUseCase.UploadCommand(
                                        ownerA,
                                        null,
                                        AssetKind.IMAGE_AVATAR,
                                        AssetVisibility.PRIVATE,
                                        "a.jpg",
                                        "image/jpeg",
                                        sampleJpegWithExif(),
                                        "t1")))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        service.upload(
                                new MediaAssetUseCase.UploadCommand(
                                        ownerA,
                                        UUID.randomUUID(),
                                        null,
                                        AssetVisibility.PRIVATE,
                                        "a.jpg",
                                        "image/jpeg",
                                        sampleJpegWithExif(),
                                        "t1")))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        service.upload(
                                new MediaAssetUseCase.UploadCommand(
                                        ownerA,
                                        UUID.randomUUID(),
                                        AssetKind.IMAGE_AVATAR,
                                        AssetVisibility.PRIVATE,
                                        "a.jpg",
                                        "image/jpeg",
                                        new byte[0],
                                        "t1")))
                .isInstanceOf(MediaException.class);
        assertThatThrownBy(() ->
                        service.upload(
                                new MediaAssetUseCase.UploadCommand(
                                        ownerA,
                                        UUID.randomUUID(),
                                        AssetKind.IMAGE_AVATAR,
                                        AssetVisibility.PRIVATE,
                                        "big.jpg",
                                        "image/jpeg",
                                        new byte[1025],
                                        "t1")))
                .isInstanceOf(MediaException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);

        // Upload clean JPEG -> READY + idempotent replay + conflict
        UUID idem1 = UUID.randomUUID();
        MediaAssetUseCase.UploadResult uploaded =
                service.upload(
                        new MediaAssetUseCase.UploadCommand(
                                ownerA,
                                idem1,
                                AssetKind.IMAGE_AVATAR,
                                AssetVisibility.PRIVATE,
                                "avatar.jpg",
                                "image/jpeg",
                                sampleJpegWithExif(),
                                "t2"));
        assertThat(uploaded.replayed()).isFalse();
        assertThat(uploaded.asset().status()).isEqualTo(AssetStatus.READY);
        assertThat(outbox).anyMatch(e -> e.type().equals("AssetReady.v1"));

        MediaAssetUseCase.UploadResult replay =
                service.upload(
                        new MediaAssetUseCase.UploadCommand(
                                ownerA,
                                idem1,
                                AssetKind.IMAGE_AVATAR,
                                AssetVisibility.PRIVATE,
                                "avatar.jpg",
                                "image/jpeg",
                                sampleJpegWithExif(),
                                "t3"));
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.asset().assetId()).isEqualTo(uploaded.asset().assetId());

        assertThatThrownBy(() ->
                        service.upload(
                                new MediaAssetUseCase.UploadCommand(
                                        ownerA,
                                        idem1,
                                        AssetKind.IMAGE_EVIDENCE,
                                        AssetVisibility.PRIVATE,
                                        "avatar.jpg",
                                        "image/jpeg",
                                        sampleJpegWithExif(),
                                        "t4")))
                .isInstanceOf(MediaException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT);

        // ACL enforcement: studentB denied until granted; range download works; revoked -> denied
        UUID assetId = uploaded.asset().assetId();
        assertThatThrownBy(() -> service.getMetadata(studentB, Set.of("STUDENT"), false, assetId))
                .isInstanceOf(MediaException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        service.grantReadAccess(ownerA, Set.of("STUDENT"), false, assetId, studentB, "t5");
        assertThat(service.getMetadata(studentB, Set.of("STUDENT"), false, assetId).assetId())
                .isEqualTo(assetId);
        MediaAssetUseCase.AssetDownloadResult rangeRes =
                service.openDownload(
                        new MediaAssetUseCase.DownloadCommand(
                                studentB, Set.of("STUDENT"), false, assetId, 0L, 3L));
        try (InputStream is = rangeRes.stream()) {
            assertThat(is.readAllBytes()).hasSize(4);
        }
        assertThatThrownBy(() ->
                        service.openDownload(
                                new MediaAssetUseCase.DownloadCommand(
                                        studentB, Set.of("STUDENT"), false, assetId, 999L, 1000L)))
                .isInstanceOf(MediaException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.REQUESTED_RANGE_NOT_SATISFIABLE);

        service.revokeReadAccess(ownerA, Set.of("STUDENT"), false, assetId, studentB, "t6");
        assertThatThrownBy(() ->
                        service.openDownload(
                                new MediaAssetUseCase.DownloadCommand(
                                        studentB, Set.of("STUDENT"), false, assetId, null, null)))
                .isInstanceOf(MediaException.class);

        // Infected PDF -> REJECTED + AssetRejected.v1 + download denied
        byte[] eicarPdf =
                ("%PDF-1.7\nX5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")
                        .getBytes(StandardCharsets.US_ASCII);
        MediaAssetUseCase.UploadResult infected =
                service.upload(
                        new MediaAssetUseCase.UploadCommand(
                                ownerA,
                                UUID.randomUUID(),
                                AssetKind.DOCUMENT_PDF,
                                AssetVisibility.PRIVATE,
                                "doc.pdf",
                                "application/pdf",
                                eicarPdf,
                                "t7"));
        assertThat(infected.asset().status()).isEqualTo(AssetStatus.REJECTED);
        assertThat(outbox).anyMatch(e -> e.type().equals("AssetRejected.v1"));
        assertThatThrownBy(() ->
                        service.openDownload(
                                new MediaAssetUseCase.DownloadCommand(
                                        ownerA,
                                        Set.of("STUDENT"),
                                        false,
                                        infected.asset().assetId(),
                                        null,
                                        null)))
                .isInstanceOf(MediaException.class);

        // Scanner failure -> stays QUARANTINED and inaccessible to download
        scannerRef.set((c, m) -> MalwareScannerPort.ScanResult.error("SCANNER_DOWN"));
        MediaAssetUseCase.UploadResult quarantined =
                service.upload(
                        new MediaAssetUseCase.UploadCommand(
                                ownerA,
                                UUID.randomUUID(),
                                AssetKind.DOCUMENT_PDF,
                                null,
                                "doc2.pdf",
                                "application/pdf",
                                "%PDF-1.7\nclean".getBytes(StandardCharsets.US_ASCII),
                                "t8"));
        assertThat(quarantined.asset().status()).isEqualTo(AssetStatus.QUARANTINED);
        assertThatThrownBy(() ->
                        service.openDownload(
                                new MediaAssetUseCase.DownloadCommand(
                                        ownerA,
                                        Set.of("STUDENT"),
                                        false,
                                        quarantined.asset().assetId(),
                                        null,
                                        null)))
                .isInstanceOf(MediaException.class);

        // Quota exceeded (owner quota = 1500 bytes)
        scannerRef.set(new BasicSignatureScannerAdapter());
        byte[] bigPdf = new byte[1490];
        System.arraycopy("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII), 0, bigPdf, 0, 9);
        assertThatThrownBy(() ->
                        service.upload(
                                new MediaAssetUseCase.UploadCommand(
                                        ownerA,
                                        UUID.randomUUID(),
                                        AssetKind.DOCUMENT_PDF,
                                        AssetVisibility.PRIVATE,
                                        "quota.pdf",
                                        "application/pdf",
                                        bigPdf,
                                        "t9")))
                .isInstanceOf(MediaException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);

        // Unauthorized delete denied; OWNER delete marks DELETED with retention
        assertThatThrownBy(() ->
                        service.deleteAsset(studentB, Set.of("STUDENT"), false, assetId, "t10"))
                .isInstanceOf(MediaException.class);
        service.deleteAsset(adminOwner, Set.of("OWNER"), false, assetId, "t11");
        assertThat(assetRepo.findById(assetId).orElseThrow().status())
                .isEqualTo(AssetStatus.DELETED);
        assertThat(assetRepo.findById(assetId).orElseThrow().retentionUntil())
                .isEqualTo(T0.plus(Duration.ofDays(30)));
    }

    static byte[] sampleJpegWithExif() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8); // SOI
        byte[] exifPayload = "Exif\0\0GPS_LAT_SECRET".getBytes(StandardCharsets.ISO_8859_1);
        out.write(0xFF);
        out.write(0xE1); // APP1 EXIF
        int len = exifPayload.length + 2;
        out.write((len >> 8) & 0xFF);
        out.write(len & 0xFF);
        out.writeBytes(exifPayload);
        out.write(0xFF);
        out.write(0xDA); // SOS
        out.writeBytes(new byte[] {0x00, 0x08, 0x01, 0x02, 0x03, 0x04});
        out.write(0xFF);
        out.write(0xD9); // EOI
        return out.toByteArray();
    }

    static byte[] samplePngWithMetadata() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        writePngChunk(out, "IHDR", new byte[13]);
        writePngChunk(
                out, "tEXt", "Camera\0CAMERA_SERIAL_123".getBytes(StandardCharsets.ISO_8859_1));
        writePngChunk(out, "IDAT", new byte[] {1, 2, 3, 4});
        writePngChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void writePngChunk(ByteArrayOutputStream out, String type, byte[] data) {
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(type.getBytes(StandardCharsets.ISO_8859_1));
        out.writeBytes(data);
        out.writeBytes(new byte[] {0, 0, 0, 0}); // CRC placeholder for structural test
    }

    private static final class InMemoryAssetRepo implements MediaAssetRepository {
        private final Map<UUID, MediaAsset> store = new HashMap<>();

        @Override
        public Optional<MediaAsset> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<MediaAsset> findByOwnerAndIdempotencyKey(
                UUID ownerId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(a ->
                            a.ownerId().equals(ownerId)
                                    && a.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public long sumActiveBytesByOwner(UUID ownerId) {
            return store.values().stream()
                    .filter(a ->
                            a.ownerId().equals(ownerId)
                                    && (a.status() == AssetStatus.QUARANTINED
                                            || a.status() == AssetStatus.READY))
                    .mapToLong(MediaAsset::sizeBytes)
                    .sum();
        }

        @Override
        public MediaAsset save(MediaAsset asset) {
            store.put(asset.id(), asset);
            return asset;
        }
    }

    private static final class InMemoryGrantRepo implements AssetGrantRepository {
        private final List<AssetGrant> grants = new ArrayList<>();

        @Override
        public boolean hasActiveGrant(UUID assetId, UUID subjectId, AssetGrantScope scope) {
            return findActiveGrant(assetId, subjectId, scope).isPresent();
        }

        @Override
        public Optional<AssetGrant> findActiveGrant(
                UUID assetId, UUID subjectId, AssetGrantScope scope) {
            return grants.stream()
                    .filter(g ->
                            g.assetId().equals(assetId)
                                    && g.subjectId().equals(subjectId)
                                    && g.scope() == scope
                                    && g.isActive())
                    .findFirst();
        }

        @Override
        public AssetGrant save(AssetGrant grant) {
            grants.add(grant);
            return grant;
        }

        @Override
        public void revoke(UUID assetId, UUID subjectId, AssetGrantScope scope, Instant now) {
            grants.stream()
                    .filter(g ->
                            g.assetId().equals(assetId)
                                    && g.subjectId().equals(subjectId)
                                    && g.scope() == scope)
                    .forEach(g -> g.revoke(now));
        }
    }
}
