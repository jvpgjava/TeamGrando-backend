package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetStatus;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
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
class TrainingEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CoachAssignmentRepository coachAssignmentRepository;
    @Autowired private MediaAssetRepository mediaAssetRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private InMemoryAuthThrottleAdapter throttleAdapter;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        PostgresTestSupport.registerTestDatabaseProperties(registry);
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
    void catalogVersioningImmutabilityAuthorizationMediaGateAndConcurrencyEndToEnd()
            throws Exception {
        Instant now = Instant.now();
        Account coachA = createAccount("coach.a@teamgrando.local", "Coach A", Set.of(Role.COACH));
        Account coachB = createAccount("coach.b@teamgrando.local", "Coach B", Set.of(Role.COACH));
        Account student =
                createAccount("student.tr@teamgrando.local", "Aluno Treino", Set.of(Role.STUDENT));

        // Active link ONLY between coachA and student
        coachAssignmentRepository.save(
                new CoachAssignment(
                        UUID.randomUUID(),
                        coachA.id(),
                        student.id(),
                        now.minusSeconds(60),
                        null,
                        null,
                        coachA.id(),
                        now));

        String coachAToken = loginMobile("coach.a@teamgrando.local");
        String coachBToken = loginMobile("coach.b@teamgrando.local");
        String studentToken = loginMobile("student.tr@teamgrando.local");

        // Prepare a QUARANTINED media asset in Postgres
        UUID mediaId = UUID.randomUUID();
        MediaAsset quarantinedAsset =
                new MediaAsset(
                        mediaId,
                        coachA.id(),
                        AssetKind.VIDEO_CLIP,
                        "2026/12/" + mediaId + ".mp4",
                        "video/mp4",
                        2048L,
                        "a".repeat(64),
                        AssetStatus.QUARANTINED,
                        AssetVisibility.PRIVATE,
                        null,
                        UUID.randomUUID(),
                        null,
                        now,
                        now,
                        null);
        mediaAssetRepository.save(quarantinedAsset);

        // 1. Student cannot create exercise (403)
        mockMvc.perform(
                        post("/api/v1/admin/exercises")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "name",
                                                        "Agachamento Livre",
                                                        "muscleGroup",
                                                        "Pernas",
                                                        "modality",
                                                        "EXTERNAL_WEIGHT",
                                                        "unit",
                                                        "KG",
                                                        "instructions",
                                                        "Manter tronco firme"))))
                .andExpect(status().isForbidden());

        // 2. Coach A creates exercise 1 (required media currently QUARANTINED) & exercise 2 (TIME)
        MvcResult ex1Res =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "name",
                                                                "Agachamento Livre",
                                                                "muscleGroup",
                                                                "Pernas",
                                                                "modality",
                                                                "EXTERNAL_WEIGHT",
                                                                "unit",
                                                                "KG",
                                                                "instructions",
                                                                "Descer controlado até paralelo",
                                                                "accessibilityCaption",
                                                                "Vídeo demonstrativo do"
                                                                        + " agachamento",
                                                                "mediaSource",
                                                                "Team Grando",
                                                                "mediaLicense",
                                                                "Proprietária",
                                                                "mediaAssetId",
                                                                mediaId.toString(),
                                                                "mediaRequired",
                                                                true))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.modality").value("EXTERNAL_WEIGHT"))
                        .andReturn();
        UUID ex1Id = UUID.fromString(json(ex1Res).get("id").asString());

        MvcResult ex2Res =
                mockMvc.perform(
                                post("/api/v1/admin/exercises")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "name",
                                                                "Prancha Isométrica",
                                                                "muscleGroup",
                                                                "Core",
                                                                "modality",
                                                                "TIME",
                                                                "unit",
                                                                "SECONDS",
                                                                "instructions",
                                                                "Alinhar quadril e ombros"))))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID ex2Id = UUID.fromString(json(ex2Res).get("id").asString());

        // 3. Stale If-Match on exercise update returns 412
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}", ex1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"9\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("name", "Stale"))))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        // 4. Coach A creates plan and inspects draft
        MvcResult planRes =
                mockMvc.perform(
                                post("/api/v1/coach/plans")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "title",
                                                                "Força Base",
                                                                "description",
                                                                "Mesociclo 1"))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.draftVersionId").isNotEmpty())
                        .andReturn();
        UUID planId = UUID.fromString(json(planRes).get("id").asString());

        // Coach B cannot read coach A's draft (403)
        mockMvc.perform(
                        get("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken))
                .andExpect(status().isForbidden());

        // Student cannot edit draft (403)
        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("days", java.util.List.of()))))
                .andExpect(status().isForbidden());

        // 5. Invalid rep range (repMin > repMax) returns 422
        String invalidRangeBody =
                """
                {
                  "title": "Força Base",
                  "days": [
                    {
                      "ordinal": 1,
                      "name": "Dia A",
                      "exercises": [
                        {
                          "exerciseId": "%s",
                          "ordinal": 1,
                          "targetSets": 4,
                          "repMin": 12,
                          "repMax": 6,
                          "restSeconds": 90
                        }
                      ]
                    }
                  ]
                }
                """
                        .formatted(ex1Id);
        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidRangeBody))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNPROCESSABLE_ENTITY"));

        // 6. Valid draft update succeeds with ETag "1"
        String validDraftV1 =
                """
                {
                  "title": "Força Base V1",
                  "description": "Mesociclo inicial",
                  "days": [
                    {
                      "ordinal": 1,
                      "name": "Inferiores + Core",
                      "exercises": [
                        {
                          "exerciseId": "%s",
                          "ordinal": 1,
                          "targetSets": 4,
                          "repMin": 6,
                          "repMax": 8,
                          "restSeconds": 120,
                          "loadHint": "RPE 8"
                        },
                        {
                          "exerciseId": "%s",
                          "ordinal": 2,
                          "targetSets": 3,
                          "durationSeconds": 45,
                          "restSeconds": 45
                        }
                      ]
                    }
                  ]
                }
                """
                        .formatted(ex1Id, ex2Id);
        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validDraftV1))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.days[0].exercises.length()").value(2));

        // Stale draft update with old ETag "0" fails with 412
        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validDraftV1))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        // 7. Publish blocked (422) because required media is QUARANTINED
        UUID publishKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/coach/plans/{id}/publish", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header("Idempotency-Key", publishKey.toString()))
                .andExpect(status().isUnprocessableContent());

        // Mark media READY -> publish succeeds (idempotent on replay)
        quarantinedAsset.markReady(now);
        mediaAssetRepository.save(quarantinedAsset);

        MvcResult pubRes =
                mockMvc.perform(
                                post("/api/v1/coach/plans/{id}/publish", planId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                        .header("Idempotency-Key", publishKey.toString()))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.versionNumber").value(1))
                        .andExpect(jsonPath("$.status").value("PUBLISHED"))
                        .andReturn();
        UUID publishedV1Id = UUID.fromString(json(pubRes).get("id").asString());

        mockMvc.perform(
                        post("/api/v1/coach/plans/{id}/publish", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header("Idempotency-Key", publishKey.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(publishedV1Id.toString()));

        // 8. Coach A edits draft AFTER publication -> published version remains immutable!
        String draftEditedAfterPublish =
                """
                {
                  "title": "Força Base V2 Rascunho",
                  "days": [
                    {
                      "ordinal": 1,
                      "name": "Somente Core",
                      "exercises": [
                        {
                          "exerciseId": "%s",
                          "ordinal": 1,
                          "targetSets": 5,
                          "durationSeconds": 60,
                          "restSeconds": 30
                        }
                      ]
                    }
                  ]
                }
                """
                        .formatted(ex2Id);
        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"1\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(draftEditedAfterPublish))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"2\""));

        // 9. Coach B without active link cannot assign plan to student (403)
        mockMvc.perform(
                        post("/api/v1/coach/assignments")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "studentId",
                                                        student.id().toString(),
                                                        "planVersionId",
                                                        publishedV1Id.toString(),
                                                        "validFrom",
                                                        "2026-12-20"))))
                .andExpect(status().isForbidden());

        // 10. Coach A assigns published v1 to student
        MvcResult assignRes =
                mockMvc.perform(
                                post("/api/v1/coach/assignments")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "studentId",
                                                                student.id().toString(),
                                                                "planVersionId",
                                                                publishedV1Id.toString(),
                                                                "validFrom",
                                                                "2026-12-20",
                                                                "validTo",
                                                                "2027-01-20",
                                                                "notes",
                                                                "Bloco 1"))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andReturn();
        UUID assignmentId = UUID.fromString(json(assignRes).get("id").asString());

        // Archive exercise 1 -> catalog default hides it, includeArchived=true shows it, student
        // plan preserves it
        mockMvc.perform(
                        patch("/api/v1/admin/exercises/{id}", ex1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("archived", true))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.archived").value(true));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Prancha Isométrica"));

        mockMvc.perform(
                        get("/api/v1/exercises")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .param("includeArchived", "true")
                                .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextCursor").isNotEmpty());

        // 11. Student reads GET /api/v1/me/training-plans -> sees EXACT published v1 snapshot (2
        // exercises, original title)
        mockMvc.perform(
                        get("/api/v1/me/training-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .param("activeOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].planVersion.title").value("Força Base V1"))
                .andExpect(
                        jsonPath("$.items[0].planVersion.days[0].name").value("Inferiores + Core"))
                .andExpect(jsonPath("$.items[0].planVersion.days[0].exercises.length()").value(2))
                .andExpect(
                        jsonPath("$.items[0].planVersion.days[0].exercises[0].exerciseName")
                                .value("Agachamento Livre"))
                .andExpect(
                        jsonPath("$.items[0].planVersion.days[0].exercises[0].exerciseArchived")
                                .value(true));

        // 12. Coach updates assignment with ETag and stale check
        mockMvc.perform(
                        patch("/api/v1/coach/assignments/{id}", assignmentId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "validTo",
                                                        "2027-02-01",
                                                        "notes",
                                                        "Estendido"))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.validTo").value("2027-02-01"));

        mockMvc.perform(
                        patch("/api/v1/coach/assignments/{id}", assignmentId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("notes", "Stale"))))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        // 13. Coach lists plans and sees latestPublishedVersionNumber = 1
        mockMvc.perform(
                        get("/api/v1/coach/plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].latestPublishedVersionNumber").value(1));

        // Verify audit entries were persisted
        Long auditCount =
                jdbc.sql("SELECT COUNT(*) FROM audit_entry WHERE target_type LIKE 'TRAINING_%'")
                        .query(Long.class)
                        .single();
        assertThat(auditCount).isGreaterThanOrEqualTo(6L);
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

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
