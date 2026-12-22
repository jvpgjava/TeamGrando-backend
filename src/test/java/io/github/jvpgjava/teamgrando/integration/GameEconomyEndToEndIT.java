package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class GameEconomyEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private OutboxPublisherPort outboxPublisher;
    @Autowired private OutboxProcessingUseCase outboxProcessor;
    @Autowired private GameEconomyUseCase gameEconomyUseCase;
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
    void walletLedgerLevelsRulesReversalsNotificationConcurrencyAndReconciliationEndToEnd()
            throws Exception {
        Instant now = Instant.now();
        Account student =
                createAccount("student.game@teamgrando.local", "Aluno Game", Set.of(Role.STUDENT));
        Account owner =
                createAccount("owner.game@teamgrando.local", "Owner Game", Set.of(Role.OWNER));

        String studentToken = loginMobile("student.game@teamgrando.local", null);
        String ownerPendingToken = loginMobile("owner.game@teamgrando.local", null);
        MvcResult enrollRes =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/enroll")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerPendingToken))
                        .andExpect(status().isOk())
                        .andReturn();
        String totpSecret = json(enrollRes).get("secret").asString();
        String otp = TotpGenerator.generateCode(totpSecret, Instant.now());
        MvcResult verifyRes =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/verify")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerPendingToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of("otpCode", otp))))
                        .andExpect(status().isOk())
                        .andReturn();
        String recoveryCode = json(verifyRes).get("recoveryCodes").get(0).asString();
        String ownerToken = loginMobileWithRecovery("owner.game@teamgrando.local", recoveryCode);

        // 1. Check GET /api/v1/game/levels -> rewardsEnabled=false, cashPrizesEnabled=false, L3=400
        // XP
        mockMvc.perform(
                        get("/api/v1/game/levels")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewardsEnabled").value(false))
                .andExpect(jsonPath("$.cashPrizesEnabled").value(false))
                .andExpect(jsonPath("$.levels[2].level").value(3))
                .andExpect(jsonPath("$.levels[2].minXp").value(400));

        // 2. Publish WorkoutCompleted.v1 to outbox -> process -> student receives 50 XP / 2 GC / 10
        // PS
        UUID session1Id = UUID.randomUUID();
        outboxPublisher.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "WorkoutCompleted.v1",
                        1,
                        session1Id,
                        now,
                        "t-w1",
                        Map.of(
                                "sessionId",
                                session1Id.toString(),
                                "studentId",
                                student.id().toString(),
                                "validSets",
                                "3",
                                "finishedAt",
                                "2026-12-10T15:00:00Z")));
        outboxProcessor.processPendingBatch("game-worker");

        // WorkoutCorrected.v1 for same session does NOT duplicate awards
        outboxPublisher.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "WorkoutCorrected.v1",
                        1,
                        session1Id,
                        now,
                        "t-w1-corr",
                        Map.of(
                                "sessionId", session1Id.toString(),
                                "studentId", student.id().toString(),
                                "revision", "2")));
        outboxProcessor.processPendingBatch("game-worker");

        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(50))
                .andExpect(jsonPath("$.level").value(1))
                .andExpect(jsonPath("$.availableGc").value(2))
                .andExpect(jsonPath("$.seasonalPoints").value(10))
                .andExpect(jsonPath("$.rewardsEnabled").value(false))
                .andExpect(jsonPath("$.cashPrizesEnabled").value(false));

        // 3. Concurrent writes (4 threads racing on same day cap=1 & 4 courses across threads)
        // against Postgres FOR UPDATE
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<GameEconomyUseCase.AwardResult>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                futures.add(
                        pool.submit(() -> {
                            ready.countDown();
                            go.await(5, TimeUnit.SECONDS);
                            return gameEconomyUseCase.awardForEvent(
                                    new GameEconomyUseCase.AwardEventCommand(
                                            student.id(),
                                            GameEventType.COURSE_COMPLETED,
                                            "course-race-" + idx,
                                            Instant.parse("2026-12-11T12:00:00Z"),
                                            "t-race-" + idx));
                        }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            int totalApplied = 0;
            for (Future<GameEconomyUseCase.AwardResult> f : futures) {
                if (f.get(10, TimeUnit.SECONDS).applied()) {
                    totalApplied++;
                }
            }
            assertThat(totalApplied).isEqualTo(4);
        } finally {
            pool.shutdownNow();
        }

        // Total XP = 50 + 4*100 = 450 XP => Level 3!
        // Total GC = 2 + 4*5 + 2*5 (L2 + L3 unique bonuses) = 32 GC
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(450))
                .andExpect(jsonPath("$.level").value(3))
                .andExpect(jsonPath("$.highestLevelAchieved").value(3))
                .andExpect(jsonPath("$.availableGc").value(32));

        // 4. Student cannot call admin game endpoints (403)
        mockMvc.perform(
                        get("/api/v1/admin/game/rules")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // 5. Owner creates & activates v2 rule for future events
        MvcResult ruleRes =
                mockMvc.perform(
                                post("/api/v1/admin/game/rules")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "eventType",
                                                                "WORKOUT_COMPLETED",
                                                                "xpDelta",
                                                                60,
                                                                "psDelta",
                                                                12,
                                                                "gcDelta",
                                                                3,
                                                                "dailyCap",
                                                                1,
                                                                "description",
                                                                "Regra v2 futura"))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.versionNumber").value(2))
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andReturn();
        UUID ruleV2Id = UUID.fromString(json(ruleRes).get("id").asString());

        mockMvc.perform(
                        post("/api/v1/admin/game/rules/{id}/activate", ruleV2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "activeFrom",
                                                        Instant.now()
                                                                .plusSeconds(3600)
                                                                .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 6. Owner reverses 100 XP -> Level drops from 3 to 2, notification ECONOMY_REVERSAL
        // delivered via outbox
        UUID courseXpEntryId =
                jdbc.sql(
                                """
                                SELECT id FROM game_ledger_entry
                                WHERE student_id = :sid AND asset_type = 'XP' AND source_id = 'course-race-0'
                                """)
                        .param("sid", student.id())
                        .query(UUID.class)
                        .single();

        // Exceeding original fails with 422
        mockMvc.perform(
                        post("/api/v1/admin/game/reversals")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "sourceEntryId",
                                                        courseXpEntryId.toString(),
                                                        "amount",
                                                        150,
                                                        "reason",
                                                        "Excede"))))
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(
                        post("/api/v1/admin/game/reversals")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "sourceEntryId",
                                                        courseXpEntryId.toString(),
                                                        "amount",
                                                        100,
                                                        "reason",
                                                        "Auditoria de curso"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.previousLevel").value(3))
                .andExpect(jsonPath("$.currentLevel").value(2));

        // Process outbox -> student receives ECONOMY_REVERSAL notification
        outboxProcessor.processPendingBatch("game-worker");
        mockMvc.perform(
                        get("/api/v1/me/notifications")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].type").value("ECONOMY_REVERSAL"));

        // Re-reaching level 3 does NOT award duplicate Level 3 GC bonus
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        student.id(),
                        GameEventType.COURSE_COMPLETED,
                        "course-recover-1",
                        Instant.parse("2026-12-12T12:00:00Z"),
                        "t-recover"));
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(450))
                .andExpect(jsonPath("$.level").value(3))
                .andExpect(jsonPath("$.availableGc").value(37));

        // Ledger pagination & reconciliation
        mockMvc.perform(
                        get("/api/v1/me/ledger")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.hasMore").value(true));

        GameEconomyUseCase.ReconciliationReport reconciliation =
                gameEconomyUseCase.reconcileBalances(student.id());
        assertThat(reconciliation.balanced()).isTrue();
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

    private String loginMobile(String email, String otpCode) throws Exception {
        Map<String, Object> body =
                otpCode != null
                        ? Map.of(
                                "email",
                                email,
                                "password",
                                "StrongPass!2026",
                                "otpCode",
                                otpCode,
                                "deviceLabel",
                                "Test-Phone")
                        : Map.of(
                                "email",
                                email,
                                "password",
                                "StrongPass!2026",
                                "deviceLabel",
                                "Test-Phone");
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("X-Client-Transport", "MOBILE")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(body)))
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
