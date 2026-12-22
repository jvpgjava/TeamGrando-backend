package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetStatus;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class HabitEndToEndIT {

    @TempDir static Path mediaTempDir;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CoachAssignmentRepository coachAssignmentRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private MediaAssetRepository mediaAssetRepository;
    @Autowired private OutboxProcessingUseCase outboxProcessor;
    @Autowired private GameEconomyUseCase gameEconomyUseCase;
    @Autowired private InMemoryAuthThrottleAdapter throttleAdapter;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        PostgresTestSupport.registerTestDatabaseProperties(registry);
        registry.add("app.media.root", () -> mediaTempDir.toString());
        registry.add("app.media.max-image-bytes", () -> "65536");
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
        jdbc.sql("DELETE FROM identity_privacy_request").update();
        jdbc.sql("DELETE FROM identity_consent").update();
        jdbc.sql("DELETE FROM identity_password_reset_token").update();
        jdbc.sql("DELETE FROM identity_invitation").update();
        jdbc.sql("DELETE FROM identity_coach_assignment").update();
        jdbc.sql("DELETE FROM identity_mfa_recovery_code").update();
        jdbc.sql("DELETE FROM identity_mfa_factor").update();
        jdbc.sql("DELETE FROM identity_session").update();
        jdbc.sql("DELETE FROM identity_audit_event").update();
        jdbc.sql("DELETE FROM identity_role_assignment").update();
        jdbc.sql("DELETE FROM identity_account").update();
        throttleAdapter.clearAll();
    }

    @Test
    void habitsTemplatesGoalsCheckinsMediaAclApprovalRevocationCompensationAndAppealEndToEnd()
            throws Exception {
        Instant now = Instant.now();
        Account owner =
                createAccount("owner.habit@teamgrando.local", "Owner Habit", Set.of(Role.OWNER));
        Account coachA =
                createAccount("coach.habit.a@teamgrando.local", "Coach A", Set.of(Role.COACH));
        Account coachB =
                createAccount("coach.habit.b@teamgrando.local", "Coach B", Set.of(Role.COACH));
        Account student =
                createAccount(
                        "student.habit@teamgrando.local", "Aluno Hábitos", Set.of(Role.STUDENT));

        coachAssignmentRepository.save(
                new CoachAssignment(
                        UUID.randomUUID(),
                        coachA.id(),
                        student.id(),
                        now.minusSeconds(60),
                        null,
                        null,
                        owner.id(),
                        now));

        // Authenticate actors (OWNER completes MFA and obtains verified JWT via recoveryCode)
        String ownerPendingJwt = loginMobile("owner.habit@teamgrando.local");
        MvcResult enrollRes =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/enroll")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerPendingJwt))
                        .andExpect(status().isOk())
                        .andReturn();
        String secret = json(enrollRes).get("secret").asString();
        MvcResult verifyRes =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/verify")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerPendingJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"otpCode\":\""
                                                        + TotpGenerator.generateCode(
                                                                secret, Instant.now())
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String recoveryCode = json(verifyRes).get("recoveryCodes").get(0).asString();
        String ownerToken = loginMobileWithRecovery("owner.habit@teamgrando.local", recoveryCode);
        String coachAToken = loginMobile("coach.habit.a@teamgrando.local");
        String coachBToken = loginMobile("coach.habit.b@teamgrando.local");
        String studentToken = loginMobile("student.habit@teamgrando.local");

        // 1. Seed templates visible to student (3 inclusive defaults)
        MvcResult templatesRes =
                mockMvc.perform(
                                get("/api/v1/habit-templates")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + studentToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(3))
                        .andReturn();
        JsonNode templatesArr = json(templatesRes);
        String hydrationTemplateId = null;
        String studyTemplateId = null;
        for (JsonNode item : templatesArr) {
            if ("HYDRATION_LOG".equals(item.get("code").asString())) {
                hydrationTemplateId = item.get("id").asString();
            } else if ("STUDY_PREP".equals(item.get("code").asString())) {
                studyTemplateId = item.get("id").asString();
            }
        }
        assertThat(hydrationTemplateId).isNotBlank();
        assertThat(studyTemplateId).isNotBlank();

        // Student forbidden from creating admin templates; OWNER creates inclusive template
        mockMvc.perform(
                        post("/api/v1/admin/habit-templates")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "code",
                                                        "NO_ACCESS",
                                                        "title",
                                                        "Nope",
                                                        "description",
                                                        "Nope",
                                                        "frequency",
                                                        "DAILY",
                                                        "proofPolicy",
                                                        "NONE",
                                                        "autoApprove",
                                                        true))))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/admin/habit-templates")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "code",
                                                        "JOURNAL_CHECK",
                                                        "title",
                                                        "Diário de foco",
                                                        "description",
                                                        "Registro diário de foco com alternativa"
                                                                + " textual",
                                                        "frequency",
                                                        "DAILY",
                                                        "proofPolicy",
                                                        "REQUIRED_WITH_ALTERNATIVE",
                                                        "accessibleAlternative",
                                                        "Escrever 1 frase sobre o objetivo do dia",
                                                        "autoApprove",
                                                        false))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("JOURNAL_CHECK"));

        // 2. Create & PATCH goals with ETag / If-Match
        MvcResult autoGoalRes =
                mockMvc.perform(
                                post("/api/v1/me/habits")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "templateId",
                                                                hydrationTemplateId,
                                                                "timezone",
                                                                "America/Sao_Paulo",
                                                                "startDate",
                                                                "2026-12-01"))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andReturn();
        String autoGoalId = json(autoGoalRes).get("id").asString();

        // Stale If-Match returns 412, valid If-Match updates to version 1
        mockMvc.perform(
                        patch("/api/v1/me/habits/" + autoGoalId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header(HttpHeaders.IF_MATCH, "\"99\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hidratação 2.5L\"}"))
                .andExpect(status().isPreconditionFailed());

        mockMvc.perform(
                        patch("/api/v1/me/habits/" + autoGoalId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Hidratação 2.5L\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.title").value("Hidratação 2.5L"));

        MvcResult proofGoalRes =
                mockMvc.perform(
                                post("/api/v1/me/habits")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "templateId",
                                                                studyTemplateId,
                                                                "title",
                                                                "Preparação diária",
                                                                "timezone",
                                                                "America/Sao_Paulo",
                                                                "startDate",
                                                                "2026-12-01"))))
                        .andExpect(status().isCreated())
                        .andReturn();
        String proofGoalId = json(proofGoalRes).get("id").asString();

        // 3. Auto-approved habit check-in + duplicate period blocked (409) -> no double XP/GC
        UUID autoIdem = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/me/habits/" + autoGoalId + "/checkins")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header("Idempotency-Key", autoIdem.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"localDate\":\"2026-12-10\",\"note\":\"2.5L hoje\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.periodKey").value("2026-12-10"));

        mockMvc.perform(
                        post("/api/v1/me/habits/" + autoGoalId + "/checkins")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"localDate\":\"2026-12-10\"}"))
                .andExpect(status().isConflict());

        outboxProcessor.processPendingBatch("test-worker");
        // Default V7 seed rule HABIT_APPROVED: +10 XP, +1 GC, +3 PS
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(10))
                .andExpect(jsonPath("$.availableGc").value(1));

        // 4. Non-READY (QUARANTINED) media rejected with 422
        UUID quarantinedId = UUID.randomUUID();
        mediaAssetRepository.save(
                new MediaAsset(
                        quarantinedId,
                        student.id(),
                        AssetKind.IMAGE_EVIDENCE,
                        "2026/12/" + quarantinedId + ".png",
                        "image/png",
                        128L,
                        "a".repeat(64),
                        AssetStatus.QUARANTINED,
                        AssetVisibility.PRIVATE,
                        null,
                        UUID.randomUUID(),
                        null,
                        now,
                        now,
                        null));
        mockMvc.perform(
                        post("/api/v1/me/habits/" + proofGoalId + "/checkins")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "localDate",
                                                        "2026-12-11",
                                                        "assetId",
                                                        quarantinedId.toString()))))
                .andExpect(status().isUnprocessableContent());

        // 5. Upload two REAL PNG evidence images with identical bytes -> READY, second flags
        // duplicateHashSignal=true WITHOUT auto-condemnation
        byte[] pngBytes = samplePngBytes();
        String readyAsset1 = uploadEvidencePng(studentToken, "proof1.png", pngBytes);
        String readyAsset2 = uploadEvidencePng(studentToken, "proof2.png", pngBytes);

        MvcResult proofCheckin1Res =
                mockMvc.perform(
                                post("/api/v1/me/habits/" + proofGoalId + "/checkins")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "localDate",
                                                                "2026-12-11",
                                                                "assetId",
                                                                readyAsset1,
                                                                "note",
                                                                "Foto do caderno"))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("SUBMITTED"))
                        .andExpect(jsonPath("$.duplicateHashSignal").value(false))
                        .andReturn();
        String proofCheckin1Id = json(proofCheckin1Res).get("id").asString();

        mockMvc.perform(
                        post("/api/v1/me/habits/" + proofGoalId + "/checkins")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "localDate",
                                                        "2026-12-12",
                                                        "assetId",
                                                        readyAsset2,
                                                        "note",
                                                        "Mesma imagem dia seguinte"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.duplicateHashSignal").value(true));

        // Accessible alternative works WITHOUT any media/body photo
        mockMvc.perform(
                        post("/api/v1/me/habits/" + proofGoalId + "/checkins")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "localDate",
                                                        "2026-12-13",
                                                        "usedAccessibleAlternative",
                                                        true,
                                                        "note",
                                                        "Revisei 20 flashcards de fisiologia"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.usedAccessibleAlternative").value(true));

        // 6. BOLA & Minimal Evidence ACL: unlinked Coach B gets empty queue, 403 on review, 403 on
        // download; linked Coach A sees queue, receives READ ACL, downloads private evidence (200)
        mockMvc.perform(
                        get("/api/v1/admin/habit-reviews")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/assets/" + readyAsset1 + "/download")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        post("/api/v1/admin/habit-checkins/" + proofCheckin1Id + "/review")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"APPROVE\",\"reason\":\"Sem vínculo\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/admin/habit-reviews")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3));

        mockMvc.perform(
                        get("/api/v1/assets/" + readyAsset1 + "/download")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken))
                .andExpect(status().isOk());

        // 7. Coach A approves proofCheckin1 -> outbox awards XP/GC (+10 XP -> 20 XP, +1 GC -> 2
        // GC)
        mockMvc.perform(
                        post("/api/v1/admin/habit-checkins/" + proofCheckin1Id + "/review")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"decision\":\"APPROVE\",\"reason\":\"Evidência"
                                                + " conferida\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkin.status").value("APPROVED"));

        outboxProcessor.processPendingBatch("test-worker");
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(20))
                .andExpect(jsonPath("$.availableGc").value(2));

        // 8. False-photo revocation: OWNER revokes proofCheckin1 -> HabitRevoked.v1 triggers
        // automatic traceable ledger compensation (back to 10 XP, 1 GC) + notification
        mockMvc.perform(
                        post("/api/v1/admin/habit-checkins/" + proofCheckin1Id + "/review")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"decision\":\"REVOKE\",\"reason\":\"Foto antiga"
                                                + " comprovada na auditoria\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkin.status").value("REVOKED"));

        outboxProcessor.processPendingBatch("test-worker");
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(10))
                .andExpect(jsonPath("$.availableGc").value(1));

        assertThat(gameEconomyUseCase.reconcileBalances(student.id()).balanced()).isTrue();

        // 9. Student opens appeal -> Coach A upholds -> restores APPROVED + sends
        // HABIT_APPEAL_RESOLVED notification
        MvcResult appealRes =
                mockMvc.perform(
                                post("/api/v1/me/habit-checkins/" + proofCheckin1Id + "/appeals")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"reason\":\"Foto foi tirada hoje no mesmo"
                                                        + " ambiente\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("OPEN"))
                        .andReturn();
        String appealId = json(appealRes).get("id").asString();

        mockMvc.perform(
                        post("/api/v1/admin/appeals/" + appealId + "/resolve")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"decision\":\"UPHELD\",\"resolutionReason\":\"Verificado"
                                                + " com o aluno\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appeal.status").value("UPHELD"))
                .andExpect(jsonPath("$.checkin.status").value("APPROVED"));

        outboxProcessor.processPendingBatch("test-worker");
        MvcResult notifRes =
                mockMvc.perform(
                                get("/api/v1/me/notifications")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + studentToken))
                        .andExpect(status().isOk())
                        .andReturn();
        String notifJson = notifRes.getResponse().getContentAsString();
        assertThat(notifJson).contains("HABIT_REVIEWED", "HABIT_APPEAL_RESOLVED");

        // Student lists own habits and check-ins
        mockMvc.perform(
                        get("/api/v1/me/habits")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(
                        get("/api/v1/me/habit-checkins")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .param("goalId", proofGoalId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3));
    }

    private String uploadEvidencePng(String token, String filename, byte[] bytes) throws Exception {
        MvcResult res =
                mockMvc.perform(
                                multipart("/api/v1/assets")
                                        .file(
                                                new MockMultipartFile(
                                                        "file", filename, "image/png", bytes))
                                        .param("kind", "IMAGE_EVIDENCE")
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("READY"))
                        .andReturn();
        return json(res).get("assetId").asString();
    }

    private static byte[] samplePngBytes() throws Exception {
        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, 0x336699);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private Account createAccount(String email, String name, Set<Role> roles) {
        Instant now = Instant.now();
        Account account =
                Account.createActiveWithRoles(
                        UUID.randomUUID(),
                        new EmailAddress(email),
                        name,
                        passwordHasher.hash("StrongPass!2026"),
                        roles,
                        true,
                        now);
        return accountRepository.save(account);
    }

    private String loginMobile(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("X-Client-Transport", "MOBILE")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "email",
                                                                email,
                                                                "password",
                                                                "StrongPass!2026",
                                                                "deviceLabel",
                                                                "Test-Phone"))))
                        .andExpect(status().isOk())
                        .andReturn();
        return json(result).get("accessToken").asString();
    }

    private String loginMobileWithRecovery(String email, String recoveryCode) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("X-Client-Transport", "MOBILE")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "email",
                                                                email,
                                                                "password",
                                                                "StrongPass!2026",
                                                                "recoveryCode",
                                                                recoveryCode,
                                                                "deviceLabel",
                                                                "Test-Phone"))))
                        .andExpect(status().isOk())
                        .andReturn();
        return json(result).get("accessToken").asString();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
