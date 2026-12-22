package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import io.github.jvpgjava.teamgrando.media.application.port.in.MediaAssetUseCase;
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import io.github.jvpgjava.teamgrando.notification.application.port.out.EmailPort;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MediaNotificationAuditIT {

    @TempDir static Path mediaTempDir;

    @TestConfiguration
    static class CapturingEmailConfig {
        @Bean
        @Primary
        CapturingEmailPort capturingEmailPort() {
            return new CapturingEmailPort();
        }
    }

    static class CapturingEmailPort implements EmailPort {
        final List<EmailMessage> sent = new CopyOnWriteArrayList<>();

        @Override
        public void send(EmailMessage message) {
            sent.add(message);
        }

        void clear() {
            sent.clear();
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private MediaAssetUseCase mediaAssetUseCase;
    @Autowired private OutboxPublisherPort outboxPublisher;
    @Autowired private OutboxProcessingUseCase outboxProcessor;
    @Autowired private CapturingEmailPort emailPort;
    @Autowired private InMemoryAuthThrottleAdapter throttleAdapter;

    private ListAppender<ILoggingEvent> logAppender;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        PostgresTestSupport.registerTestDatabaseProperties(registry);
        registry.add("app.media.root", () -> mediaTempDir.toString());
        registry.add("app.media.max-image-bytes", () -> "4096");
        registry.add("app.media.max-document-bytes", () -> "8192");
        registry.add("app.media.max-video-bytes", () -> "16384");
    }

    @BeforeEach
    void resetState() {
        jdbc.sql("DELETE FROM reward_stock_movement").update();
        jdbc.sql("DELETE FROM reward_redemption").update();
        jdbc.sql("DELETE FROM reward_product").update();
        jdbc.sql("DELETE FROM season_snapshot").update();
        jdbc.sql("DELETE FROM season_score_event").update();
        jdbc.sql("DELETE FROM season_score").update();
        jdbc.sql("DELETE FROM season_participation").update();
        jdbc.sql("DELETE FROM season_rank_tier").update();
        jdbc.sql("DELETE FROM season_period").update();
        jdbc.sql("DELETE FROM health_goal_reflection").update();
        jdbc.sql("DELETE FROM health_goal").update();
        jdbc.sql("DELETE FROM health_measurement").update();
        jdbc.sql("DELETE FROM nutrition_diet_item").update();
        jdbc.sql("DELETE FROM nutrition_diet_plan").update();
        jdbc.sql("DELETE FROM nutrition_meal_log").update();
        jdbc.sql("DELETE FROM nutrition_label_scan").update();
        jdbc.sql("DELETE FROM nutrition_food WHERE created_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM habit_appeal").update();
        jdbc.sql("DELETE FROM habit_review").update();
        jdbc.sql("DELETE FROM habit_checkin").update();
        jdbc.sql("DELETE FROM habit_goal").update();
        jdbc.sql("DELETE FROM habit_template WHERE created_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM game_ledger_entry").update();
        jdbc.sql("DELETE FROM game_balance").update();
        jdbc.sql("DELETE FROM game_account").update();
        jdbc.sql("DELETE FROM game_rule WHERE version_number > 1").update();
        jdbc.sql("UPDATE game_rule SET status = 'ACTIVE' WHERE version_number = 1").update();
        jdbc.sql("DELETE FROM progression_rebuild_job").update();
        jdbc.sql("DELETE FROM progression_exercise_daily").update();
        jdbc.sql("DELETE FROM training_workout_correction").update();
        jdbc.sql("DELETE FROM training_workout_set").update();
        jdbc.sql("DELETE FROM training_workout_session").update();
        jdbc.sql("DELETE FROM training_plan_assignment").update();
        jdbc.sql("DELETE FROM training_prescribed_exercise").update();
        jdbc.sql("DELETE FROM training_plan_day").update();
        jdbc.sql("DELETE FROM training_plan_version").update();
        jdbc.sql("DELETE FROM training_plan").update();
        jdbc.sql("DELETE FROM training_exercise").update();
        jdbc.sql("DELETE FROM infra_inbox").update();
        jdbc.sql("DELETE FROM infra_outbox").update();
        jdbc.sql("DELETE FROM audit_entry").update();
        jdbc.sql("DELETE FROM notification_item").update();
        jdbc.sql("DELETE FROM notification_preference").update();
        jdbc.sql("DELETE FROM media_asset_grant").update();
        jdbc.sql("DELETE FROM media_asset").update();
        jdbc.sql("DELETE FROM identity_audit_event").update();
        jdbc.sql("DELETE FROM identity_privacy_request").update();
        jdbc.sql("DELETE FROM identity_consent").update();
        jdbc.sql("DELETE FROM identity_mfa_recovery_code").update();
        jdbc.sql("DELETE FROM identity_mfa_factor").update();
        jdbc.sql("DELETE FROM identity_session").update();
        jdbc.sql("DELETE FROM identity_password_reset_token").update();
        jdbc.sql("DELETE FROM identity_invitation").update();
        jdbc.sql("DELETE FROM identity_coach_assignment").update();
        jdbc.sql("DELETE FROM identity_role_assignment").update();
        jdbc.sql("DELETE FROM identity_account").update();
        emailPort.clear();
        throttleAdapter.clearAll();

        Logger logger = (Logger) LoggerFactory.getLogger("io.github.jvpgjava.teamgrando");
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);
    }

    @AfterEach
    void tearDownLogger() {
        Logger logger = (Logger) LoggerFactory.getLogger("io.github.jvpgjava.teamgrando");
        logger.detachAppender(logAppender);
    }

    @Test
    void mediaSecurityAclRangeOutboxNotificationsEmailAndAuditWorkflow() throws Exception {
        // Seed Owner (with active MFA), Student A and Student B
        Account owner =
                createActiveAccount("owner.f03@teamgrando.io", "Owner F03", Set.of(Role.OWNER));
        Account studentA =
                createActiveAccount("student.a.f03@teamgrando.io", "Aluno A", Set.of(Role.STUDENT));
        Account studentB =
                createActiveAccount("student.b.f03@teamgrando.io", "Aluno B", Set.of(Role.STUDENT));

        String ownerInitJwt = loginMobile("owner.f03@teamgrando.io", "StrongF03Pass!2026");
        MvcResult enroll =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/enroll")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerInitJwt))
                        .andExpect(status().isOk())
                        .andReturn();
        String secret =
                objectMapper
                        .readTree(enroll.getResponse().getContentAsString())
                        .get("secret")
                        .asString();
        String otp = TotpGenerator.generateCode(secret, Instant.now());
        mockMvc.perform(
                        post("/api/v1/auth/mfa/verify")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerInitJwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"otpCode\":\"" + otp + "\"}"))
                .andExpect(status().isOk());

        String ownerJwt = ownerInitJwt;
        String jwtA = loginMobile("student.a.f03@teamgrando.io", "StrongF03Pass!2026");
        String jwtB = loginMobile("student.b.f03@teamgrando.io", "StrongF03Pass!2026");

        // 1. AC-F03-01: Fake MIME, traversal, oversize, EICAR malware all rejected
        MockMultipartFile fakeMime =
                new MockMultipartFile(
                        "file",
                        "spoof.jpg",
                        "image/jpeg",
                        "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(
                        multipart("/api/v1/assets")
                                .file(fakeMime)
                                .param("kind", "IMAGE_EVIDENCE")
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

        MockMultipartFile traversal =
                new MockMultipartFile(
                        "file", "../../etc/passwd", "image/jpeg", sampleJpegWithExif());
        mockMvc.perform(
                        multipart("/api/v1/assets")
                                .file(traversal)
                                .param("kind", "IMAGE_EVIDENCE")
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        byte[] oversizeBytes = new byte[5000];
        oversizeBytes[0] = (byte) 0xFF;
        oversizeBytes[1] = (byte) 0xD8;
        oversizeBytes[2] = (byte) 0xFF;
        MockMultipartFile oversize =
                new MockMultipartFile("file", "huge.jpg", "image/jpeg", oversizeBytes);
        mockMvc.perform(
                        multipart("/api/v1/assets")
                                .file(oversize)
                                .param("kind", "IMAGE_AVATAR")
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));

        byte[] eicarPdf =
                ("%PDF-1.7\nX5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")
                        .getBytes(StandardCharsets.US_ASCII);
        MvcResult infectedRes =
                mockMvc.perform(
                                multipart("/api/v1/assets")
                                        .file(
                                                new MockMultipartFile(
                                                        "file",
                                                        "evil.pdf",
                                                        "application/pdf",
                                                        eicarPdf))
                                        .param("kind", "DOCUMENT_PDF")
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("REJECTED"))
                        .andReturn();
        String rejectedId =
                objectMapper
                        .readTree(infectedRes.getResponse().getContentAsString())
                        .get("assetId")
                        .asString();
        mockMvc.perform(
                        get("/api/v1/assets/" + rejectedId + "/download")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isNotFound());

        // 2. AC-F03-02: Upload JPEG with EXIF -> EXIF stripped, READY, ACL checked every download,
        // revoke invalidates
        byte[] jpegWithExif = sampleJpegWithExif();
        UUID uploadKey = UUID.randomUUID();
        MvcResult uploadRes =
                mockMvc.perform(
                                multipart("/api/v1/assets")
                                        .file(
                                                new MockMultipartFile(
                                                        "file",
                                                        "checkin.jpg",
                                                        "image/jpeg",
                                                        jpegWithExif))
                                        .param("kind", "IMAGE_EVIDENCE")
                                        .header("Idempotency-Key", uploadKey.toString())
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("READY"))
                        .andReturn();
        String assetId =
                objectMapper
                        .readTree(uploadRes.getResponse().getContentAsString())
                        .get("assetId")
                        .asString();

        // Student B denied (404) before ACL grant
        mockMvc.perform(
                        get("/api/v1/assets/" + assetId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        get("/api/v1/assets/" + assetId + "/download")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isNotFound());

        // Grant READ ACL to Student B -> download succeeds with security headers & EXIF stripped
        mediaAssetUseCase.grantReadAccess(
                studentA.id(),
                Set.of("STUDENT"),
                false,
                UUID.fromString(assetId),
                studentB.id(),
                "acl-1");
        MvcResult downloadRes =
                mockMvc.perform(
                                get("/api/v1/assets/" + assetId + "/download")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                        .andExpect(status().isOk())
                        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                        .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                        .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                        .andReturn();
        assertThat(downloadRes.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .contains("attachment");
        assertThat(
                        new String(
                                downloadRes.getResponse().getContentAsByteArray(),
                                StandardCharsets.ISO_8859_1))
                .doesNotContain("GPS_LAT_SECRET");

        // Revoke ACL -> Student B immediately denied again (404)
        mediaAssetUseCase.revokeReadAccess(
                studentA.id(),
                Set.of("STUDENT"),
                false,
                UUID.fromString(assetId),
                studentB.id(),
                "acl-2");
        mockMvc.perform(
                        get("/api/v1/assets/" + assetId + "/download")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isNotFound());

        // Video MP4 Range streaming (206 Partial Content)
        byte[] mp4 = new byte[64];
        mp4[4] = 'f';
        mp4[5] = 't';
        mp4[6] = 'y';
        mp4[7] = 'p';
        for (int i = 8; i < mp4.length; i++) {
            mp4[i] = (byte) i;
        }
        MvcResult videoRes =
                mockMvc.perform(
                                multipart("/api/v1/assets")
                                        .file(
                                                new MockMultipartFile(
                                                        "file", "clip.mp4", "video/mp4", mp4))
                                        .param("kind", "VIDEO_CLIP")
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("READY"))
                        .andReturn();
        String videoId =
                objectMapper
                        .readTree(videoRes.getResponse().getContentAsString())
                        .get("assetId")
                        .asString();
        MvcResult rangeRes =
                mockMvc.perform(
                                get("/api/v1/assets/" + videoId + "/download")
                                        .header(HttpHeaders.RANGE, "bytes=0-15")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                        .andExpect(status().isPartialContent())
                        .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-15/64"))
                        .andReturn();
        assertThat(rangeRes.getResponse().getContentAsByteArray()).hasSize(16);

        // Delete asset with retention -> download denied (404)
        mockMvc.perform(
                        delete("/api/v1/assets/" + assetId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isNoContent());
        mockMvc.perform(
                        get("/api/v1/assets/" + assetId + "/download")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isNotFound());

        // 3. AC-F03-03: Outbox processing + duplicate event idempotency + notifications API +
        // preferences + email integration
        int processed = outboxProcessor.processPendingBatch("test-worker-1");
        assertThat(processed).isGreaterThanOrEqualTo(3);

        // Re-run duplicate event replay (re-queue one event in DB to simulate worker
        // restart/redrive)
        UUID existingEventId =
                jdbc.sql(
                                "SELECT event_id FROM infra_outbox WHERE event_type ="
                                        + " 'AssetReady.v1' LIMIT 1")
                        .query(UUID.class)
                        .single();
        jdbc.sql(
                        "UPDATE infra_outbox SET status = 'PENDING', available_at = NOW() WHERE"
                                + " event_id = :id")
                .param("id", existingEventId)
                .update();
        outboxProcessor.processPendingBatch("test-worker-2");

        MvcResult notifsRes =
                mockMvc.perform(
                                get("/api/v1/me/notifications")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode notifItems =
                objectMapper.readTree(notifsRes.getResponse().getContentAsString()).get("items");
        // Exactly 3 notifications: 1 rejected + 2 ready (duplicate replay did NOT create a 4th!)
        assertThat(notifItems.size()).isEqualTo(3);
        String firstNotifId = notifItems.get(0).get("id").asString();

        // Mark as read: Student B gets 404 (BOLA), Student A succeeds
        mockMvc.perform(
                        patch("/api/v1/me/notifications/" + firstNotifId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isNotFound());
        mockMvc.perform(
                        patch("/api/v1/me/notifications/" + firstNotifId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        // Update notification preferences
        mockMvc.perform(
                        patch("/api/v1/me/notification-preferences")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inAppEnabled\":true,\"emailEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailEnabled").value(false));

        // Poison outbox event -> DLQ -> safe redrive
        UUID poisonId = UUID.randomUUID();
        outboxPublisher.publish(
                new DomainEventEnvelope(
                        poisonId,
                        "AssetReady.v1",
                        1,
                        studentA.id(),
                        Instant.now(),
                        "trace-dlq",
                        Map.of("ownerId", "invalid-uuid")));
        jdbc.sql("UPDATE infra_outbox SET max_attempts = 1 WHERE event_id = :id")
                .param("id", poisonId)
                .update();
        outboxProcessor.processPendingBatch("test-worker-dlq");
        String dlqStatus =
                jdbc.sql("SELECT status FROM infra_outbox WHERE event_id = :id")
                        .param("id", poisonId)
                        .query(String.class)
                        .single();
        assertThat(dlqStatus).isEqualTo("DEAD_LETTER");
        outboxProcessor.redriveDeadLetter(poisonId, owner.id(), "trace-redrive");
        String redrivenStatus =
                jdbc.sql("SELECT status FROM infra_outbox WHERE event_id = :id")
                        .param("id", poisonId)
                        .query(String.class)
                        .single();
        assertThat(redrivenStatus).isEqualTo("PENDING");

        // Invitation / password reset integrated with EmailPort (no sensitive plaintext in logs)
        mockMvc.perform(
                        post("/api/v1/auth/password/reset-request")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"student.a.f03@teamgrando.io\"}"))
                .andExpect(status().isOk());
        assertThat(emailPort.sent)
                .anyMatch(msg -> "identity.password_reset".equals(msg.templateKey()));

        // 4. GET /api/v1/admin/audit: OWNER with MFA reads minimized audit; STUDENT gets 403
        mockMvc.perform(
                        get("/api/v1/admin/audit")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isForbidden());
        MvcResult auditRes =
                mockMvc.perform(
                                get("/api/v1/admin/audit")
                                        .param("limit", "20")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items").isArray())
                        .andReturn();
        assertThat(auditRes.getResponse().getContentAsString())
                .contains(
                        "MEDIA_ASSET_READY",
                        "MEDIA_ASSET_REJECTED",
                        "MEDIA_ASSET_DELETED",
                        "OUTBOX_DLQ_REDRIVE");

        // Observability without PII / secrets in logs
        String logs =
                logAppender.list.stream()
                        .map(ILoggingEvent::getFormattedMessage)
                        .reduce("", (a, b) -> a + "\n" + b);
        assertThat(logs)
                .doesNotContain(
                        "StrongF03Pass!2026",
                        "GPS_LAT_SECRET",
                        "student.a.f03@teamgrando.io",
                        secret);
    }

    private Account createActiveAccount(String email, String name, Set<Role> roles) {
        return accountRepository.save(
                Account.createActiveWithRoles(
                        UUID.randomUUID(),
                        new EmailAddress(email),
                        name,
                        passwordHasher.hash("StrongF03Pass!2026"),
                        roles,
                        true,
                        Instant.now()));
    }

    private String loginMobile(String email, String password) throws Exception {
        MvcResult res =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header(
                                                AuthTransportHelper.CLIENT_TRANSPORT_HEADER,
                                                "mobile")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"email":"%s","password":"%s"}
                                                """
                                                        .formatted(email, password)))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(res.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private static byte[] sampleJpegWithExif() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        byte[] exifPayload = "Exif\0\0GPS_LAT_SECRET".getBytes(StandardCharsets.ISO_8859_1);
        out.write(0xFF);
        out.write(0xE1);
        int len = exifPayload.length + 2;
        out.write((len >> 8) & 0xFF);
        out.write(len & 0xFF);
        out.writeBytes(exifPayload);
        out.write(0xFF);
        out.write(0xDA);
        out.writeBytes(new byte[] {0x00, 0x08, 0x01, 0x02, 0x03, 0x04});
        out.write(0xFF);
        out.write(0xD9);
        return out.toByteArray();
    }
}
