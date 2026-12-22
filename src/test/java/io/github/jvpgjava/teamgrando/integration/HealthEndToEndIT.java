package io.github.jvpgjava.teamgrando.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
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
class HealthEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private OutboxProcessingUseCase outboxProcessor;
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
    void optionalMeasurementsPrivateGoalsNoBodyGamificationNeutralReflectionAndGateOffEndToEnd()
            throws Exception {
        Account studentA =
                createAccount("student.health.a@teamgrando.local", "Aluno A", Set.of(Role.STUDENT));
        createAccount("student.health.b@teamgrando.local", "Aluno B", Set.of(Role.STUDENT));
        createAccount("coach.health@teamgrando.local", "Coach Health", Set.of(Role.COACH));

        String tokenA = loginMobile("student.health.a@teamgrando.local");
        String tokenB = loginMobile("student.health.b@teamgrando.local");
        String coachToken = loginMobile("coach.health@teamgrando.local");

        // 1. Optional measurement with NO numeric fields is accepted (no forced body metrics!)
        MvcResult emptyRes =
                mockMvc.perform(
                                post("/api/v1/me/measurements")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"method\":\"SELF_REPORTED\",\"note\":\"Registro"
                                                        + " apenas qualitativo\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.weightKg").doesNotExist())
                        .andExpect(jsonPath("$.sharedFields.length()").value(0))
                        .andReturn();
        String emptyId = json(emptyRes).get("id").asString();

        // Implausible measurement rejected (422)
        mockMvc.perform(
                        post("/api/v1/me/measurements")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\":999.0}"))
                .andExpect(status().isUnprocessableContent());

        // Partial measurement with weight only
        MvcResult partialRes =
                mockMvc.perform(
                                post("/api/v1/me/measurements")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"takenAt\":\"2026-12-20T10:00:00Z\",\"weightKg\":76.4,\"method\":\"SCALE_HOME\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.weightKg").value(76.4))
                        .andExpect(jsonPath("$.bodyFatPct").doesNotExist())
                        .andReturn();
        String partialId = json(partialRes).get("id").asString();

        // PATCH with stale If-Match (412) and valid If-Match (200)
        mockMvc.perform(
                        patch("/api/v1/me/measurements/" + partialId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"99\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\":76.2}"))
                .andExpect(status().isPreconditionFailed());

        mockMvc.perform(
                        patch("/api/v1/me/measurements/" + partialId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"weightKg\":76.2}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.weightKg").value(76.2));

        // BOLA: Student B cannot delete Student A's measurement
        mockMvc.perform(
                        delete("/api/v1/me/measurements/" + emptyId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                                .header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isForbidden());

        // Student A deletes own measurement (204)
        mockMvc.perform(
                        delete("/api/v1/me/measurements/" + emptyId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        get("/api/v1/me/measurements")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));

        // 2. Private goals: creating and completing a body/weight goal awards ZERO XP/GC!
        MvcResult goalRes =
                mockMvc.perform(
                                post("/api/v1/me/goals")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "kind",
                                                                "WEIGHT_KG",
                                                                "title",
                                                                "Acompanhar estabilidade",
                                                                "privateTargetValue",
                                                                75.0,
                                                                "unit",
                                                                "kg"))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andReturn();
        String goalId = json(goalRes).get("id").asString();

        mockMvc.perform(
                        patch("/api/v1/me/goals/" + goalId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        outboxProcessor.processPendingBatch("test-worker");
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(0))
                .andExpect(jsonPath("$.availableGc").value(0));

        // 3. Optional reflection with requestNeutralCredit=true awards neutral credit ONCE (cap
        // 1/day)
        UUID refKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/me/goals/" + goalId + "/reflections")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", refKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"note\":\"Semana consistente nos"
                                            + " treinos\",\"moodTag\":\"CALM\",\"requestNeutralCredit\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestNeutralCredit").value(true));

        // Replay is idempotent
        mockMvc.perform(
                        post("/api/v1/me/goals/" + goalId + "/reflections")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", refKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"note\":\"Semana consistente nos"
                                            + " treinos\",\"moodTag\":\"CALM\",\"requestNeutralCredit\":true}"))
                .andExpect(status().isCreated());

        outboxProcessor.processPendingBatch("test-worker");
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(5))
                .andExpect(jsonPath("$.availableGc").value(1));

        // Student A lists goals with neutral progress & reflectionCount=1 (Student B sees none)
        mockMvc.perform(
                        get("/api/v1/me/goals")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].latestMeasuredValue").value(76.2))
                .andExpect(jsonPath("$[0].reflectionCount").value(1));
        mockMvc.perform(
                        get("/api/v1/me/goals")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 4. Shared health summary blocked (503) when ADR-08 gate is OFF
        mockMvc.perform(
                        get("/api/v1/coach/students/" + studentA.id() + "/shared-health-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachToken))
                .andExpect(status().isServiceUnavailable());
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
