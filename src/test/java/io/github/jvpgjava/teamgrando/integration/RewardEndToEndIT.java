package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import io.github.jvpgjava.teamgrando.reward.application.port.in.RewardUseCase;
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

@SpringBootTest(properties = "app.features.rewards-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RewardEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private GameEconomyUseCase gameEconomyUseCase;
    @Autowired private RewardUseCase rewardUseCase;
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
    void concurrentRaceIdempotencyCancelFulfillmentReconciliationAndPostSpendReversalEndToEnd()
            throws Exception {
        createAccount("owner.rew@teamgrando.local", "Owner Rewards", Set.of(Role.OWNER));
        Account studentA =
                createAccount("student.rew.a@teamgrando.local", "Aluno A", Set.of(Role.STUDENT));
        createAccount("student.rew.b@teamgrando.local", "Aluno B", Set.of(Role.STUDENT));

        String ownerPending = loginMobile("owner.rew@teamgrando.local");
        String tokenA = loginMobile("student.rew.a@teamgrando.local");
        String tokenB = loginMobile("student.rew.b@teamgrando.local");

        // Owner without MFA and student blocked from admin rewards
        mockMvc.perform(
                        get("/api/v1/admin/rewards")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerPending))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
        mockMvc.perform(
                        get("/api/v1/admin/rewards")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String ownerToken = verifyAndLoginOwnerWithMfa("owner.rew@teamgrando.local", ownerPending);

        // 1. OWNER+MFA creates product (price=10 GC, stock=1, limit=2) and updates with If-Match
        MvcResult createProd =
                mockMvc.perform(
                                post("/api/v1/admin/rewards")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "code", "CAMISETA-TG-PRO",
                                                                "title", "Camiseta Team Grando",
                                                                "description",
                                                                        "Dry-fit oficial Team"
                                                                                + " Grando",
                                                                "kind", "MERCH_PHYSICAL",
                                                                "priceGc", 15,
                                                                "stockAvailable", 1,
                                                                "perStudentLimit", 2,
                                                                "policyVersion", "pol-2026-v1",
                                                                "status", "ACTIVE"))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.kind").value("MERCH_PHYSICAL"))
                        .andReturn();
        UUID productId = UUID.fromString(json(createProd).get("id").asString());

        // Stale / missing If-Match rejected (412)
        mockMvc.perform(
                        patch("/api/v1/admin/rewards/{id}", productId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"priceGc\":10}"))
                .andExpect(status().isPreconditionFailed());

        mockMvc.perform(
                        patch("/api/v1/admin/rewards/{id}", productId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"priceGc\":10}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.priceGc").value(10));

        // Public catalog lists active product with rewardsEnabled=true, cashPrizesEnabled=false
        mockMvc.perform(
                        get("/api/v1/rewards")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rewardsEnabled").value(true))
                .andExpect(jsonPath("$.cashPrizesEnabled").value(false))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].priceGc").value(10));

        // 2. Credit studentA with exactly 10 GC (2 courses x 5 GC = 10 GC; plus 100 XP -> Level 2
        // +5 GC = 15 GC total!)
        // Wait: 1 course = 100 XP (reaches Level 2 -> +5 GC bonus) + 5 GC course = 10 GC total!
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        studentA.id(),
                        GameEventType.COURSE_COMPLETED,
                        "course-rew-1",
                        Instant.now(),
                        "t-rew-award"));
        assertThat(gameEconomyUseCase.getMyWallet(studentA.id()).availableGc()).isEqualTo(10L);

        // 3. REAL MULTITHREADED CONCURRENCY RACE: 2 simultaneous redemptions for stock=1 /
        // balance=10
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        UUID raceKey1 = UUID.randomUUID();
        UUID raceKey2 = UUID.randomUUID();

        List<Future<MvcResult>> futures = new ArrayList<>();
        for (UUID idemKey : List.of(raceKey1, raceKey2)) {
            futures.add(
                    pool.submit(() -> {
                        ready.countDown();
                        go.await();
                        return mockMvc.perform(
                                        post("/api/v1/me/redemptions")
                                                .header(
                                                        HttpHeaders.AUTHORIZATION,
                                                        "Bearer " + tokenA)
                                                .header("Idempotency-Key", idemKey.toString())
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        objectMapper.writeValueAsString(
                                                                Map.of(
                                                                        "productId",
                                                                        productId.toString(),
                                                                        "quantity",
                                                                        1))))
                                .andReturn();
                    }));
        }
        ready.await();
        go.countDown();

        int createdCount = 0;
        int rejectedCount = 0;
        UUID winningRedemptionId = null;
        UUID winningIdemKey = null;
        for (int i = 0; i < futures.size(); i++) {
            MvcResult r = futures.get(i).get();
            int code = r.getResponse().getStatus();
            if (code == 201) {
                createdCount++;
                winningRedemptionId = UUID.fromString(json(r).get("id").asString());
                winningIdemKey = i == 0 ? raceKey1 : raceKey2;
            } else if (code == 409 || code == 422) {
                rejectedCount++;
            }
        }
        pool.shutdownNow();

        assertThat(createdCount).as("Exactly 1 concurrent redemption must succeed").isEqualTo(1);
        assertThat(rejectedCount).as("Second concurrent redemption must fail cleanly").isEqualTo(1);
        assertThat(winningRedemptionId).isNotNull();

        // Wallet & stock MUST NEVER be negative and MUST reconcile cleanly
        GameEconomyUseCase.WalletView afterRace = gameEconomyUseCase.getMyWallet(studentA.id());
        assertThat(afterRace.availableGc()).isZero();
        assertThat(afterRace.reservedGc()).isEqualTo(10L);
        assertThat(afterRace.debtGc()).isZero();
        assertThat(gameEconomyUseCase.reconcileBalances(studentA.id()).balanced()).isTrue();
        RewardUseCase.StockReconciliationReport stockAfterRace =
                rewardUseCase.reconcileProductStock(productId);
        assertThat(stockAfterRace.balanced()).isTrue();
        assertThat(stockAfterRace.projectedAvailable()).isZero();
        assertThat(stockAfterRace.projectedReserved()).isEqualTo(1);

        // Idempotent replay returns exact same redemption without extra debit
        mockMvc.perform(
                        post("/api/v1/me/redemptions")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", winningIdemKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "productId",
                                                        productId.toString(),
                                                        "quantity",
                                                        1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(winningRedemptionId.toString()))
                .andExpect(jsonPath("$.totalCostGc").value(10));

        // BOLA: studentB cannot view or cancel studentA's redemption
        mockMvc.perform(
                        get("/api/v1/me/redemptions/{id}", winningRedemptionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/api/v1/me/redemptions/{id}/cancel", winningRedemptionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                                .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());

        // 4. StudentA cancels RESERVED redemption -> GC & stock returned cleanly
        UUID cancelKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/me/redemptions/{id}/cancel", winningRedemptionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", cancelKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Mudei de tamanho\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Replay of cancel is idempotent
        mockMvc.perform(
                        post("/api/v1/me/redemptions/{id}/cancel", winningRedemptionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", cancelKey.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(gameEconomyUseCase.getMyWallet(studentA.id()).availableGc()).isEqualTo(10L);
        assertThat(gameEconomyUseCase.getMyWallet(studentA.id()).reservedGc()).isZero();
        assertThat(rewardUseCase.reconcileProductStock(productId).projectedAvailable())
                .isEqualTo(1);
        assertThat(rewardUseCase.reconcileProductStock(productId).balanced()).isTrue();

        // 5. Reserve again -> Admin APPROVED -> FAILED (returns GC & stock cleanly)
        MvcResult secondRed =
                mockMvc.perform(
                                post("/api/v1/me/redemptions")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "productId",
                                                                productId.toString(),
                                                                "quantity",
                                                                1))))
                        .andExpect(status().isCreated())
                        .andReturn();
        String secondId = json(secondRed).get("id").asString();

        mockMvc.perform(
                        post("/api/v1/admin/redemptions/{id}/transition", secondId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"targetStatus\":\"APPROVED\",\"reason\":\"Estoque"
                                                + " OK\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(
                        post("/api/v1/admin/redemptions/{id}/transition", secondId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"targetStatus\":\"FAILED\",\"reason\":\"Fornecedor"
                                                + " indisponível\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        assertThat(gameEconomyUseCase.getMyWallet(studentA.id()).availableGc()).isEqualTo(10L);
        assertThat(rewardUseCase.reconcileProductStock(productId).projectedAvailable())
                .isEqualTo(1);

        // 6. Third redemption -> APPROVED -> FULFILLED (idempotent consumeReservedGc!)
        MvcResult thirdRed =
                mockMvc.perform(
                                post("/api/v1/me/redemptions")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "productId",
                                                                productId.toString(),
                                                                "quantity",
                                                                1))))
                        .andExpect(status().isCreated())
                        .andReturn();
        String thirdId = json(thirdRed).get("id").asString();

        UUID fulfillKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/admin/redemptions/{id}/transition", thirdId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", fulfillKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "targetStatus": "FULFILLED",
                                          "reason": "Entregue na academia",
                                          "fulfillmentRef": "RECEIPT-***42"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULFILLED"))
                .andExpect(jsonPath("$.fulfillmentRefMasked").value("RECEIPT-***42"));

        // Replay of FULFILLED transition does NOT double-consume GC or stock
        mockMvc.perform(
                        post("/api/v1/admin/redemptions/{id}/transition", thirdId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", fulfillKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "targetStatus": "FULFILLED",
                                          "reason": "Entregue na academia",
                                          "fulfillmentRef": "RECEIPT-***42"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULFILLED"));

        assertThat(gameEconomyUseCase.getMyWallet(studentA.id()).availableGc()).isZero();
        assertThat(gameEconomyUseCase.getMyWallet(studentA.id()).reservedGc()).isZero();
        assertThat(gameEconomyUseCase.reconcileBalances(studentA.id()).balanced()).isTrue();
        RewardUseCase.StockReconciliationReport finalStock =
                rewardUseCase.reconcileProductStock(productId);
        assertThat(finalStock.balanced()).isTrue();
        assertThat(finalStock.projectedAvailable()).isZero();
        assertThat(finalStock.projectedReserved()).isZero();

        // Outbox processing delivers REDEMPTION_UPDATED notifications
        outboxProcessor.processPendingBatch("reward-it-worker");
        mockMvc.perform(
                        get("/api/v1/me/notifications")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.type == 'REDEMPTION_UPDATED')]").isNotEmpty());

        // Cursor pagination on my redemptions & admin redemptions
        MvcResult page1 =
                mockMvc.perform(
                                get("/api/v1/me/redemptions?limit=2")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items.length()").value(2))
                        .andExpect(jsonPath("$.hasMore").value(true))
                        .andReturn();
        String cursor = json(page1).get("nextCursor").asString();
        mockMvc.perform(
                        get("/api/v1/me/redemptions?limit=2&cursor=" + cursor)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.hasMore").value(false));

        mockMvc.perform(
                        get("/api/v1/admin/redemptions?status=FULFILLED&limit=10")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(thirdId));

        // 7. POST-SPEND REVERSAL (AC-F12-03): Reverse the 5 GC course award AFTER student spent all
        // 10 GC!
        // Fulfilled redemption remains intact; student wallet gets available=0, debt=5,
        // balanced=true;
        // and new redemption is blocked by active debt (409 Conflict)!
        UUID gcCreditEntryId =
                jdbc.sql(
                                """
                                SELECT id FROM game_ledger_entry
                                WHERE student_id = :sid AND asset_type = 'GC' AND delta = 5
                                  AND source_type = 'COURSE_COMPLETED'
                                LIMIT 1
                                """)
                        .param("sid", studentA.id())
                        .query(UUID.class)
                        .single();

        mockMvc.perform(
                        post("/api/v1/admin/game/reversals")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "sourceEntryId",
                                                        gcCreditEntryId.toString(),
                                                        "amount",
                                                        5,
                                                        "reason",
                                                        "Estorno pós-gasto por revisão de"
                                                                + " auditoria"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableBalance").value(0))
                .andExpect(jsonPath("$.debtBalance").value(5));

        assertThat(gameEconomyUseCase.reconcileBalances(studentA.id()).balanced()).isTrue();

        // Fulfilled redemption stays FULFILLED
        mockMvc.perform(
                        get("/api/v1/me/redemptions/{id}", thirdId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULFILLED"));

        // Restock product to 2 so stock isn't the blocker; debt > 0 MUST block redemption (409)!
        MvcResult prodNow =
                mockMvc.perform(
                                get("/api/v1/admin/rewards")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                        .andExpect(status().isOk())
                        .andReturn();
        long latestVersion = json(prodNow).get(0).get("version").asLong();
        mockMvc.perform(
                        patch("/api/v1/admin/rewards/{id}", productId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header(HttpHeaders.IF_MATCH, "\"" + latestVersion + "\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"stockAvailable\":2,\"perStudentLimit\":5}"))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post("/api/v1/me/redemptions")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "productId",
                                                        productId.toString(),
                                                        "quantity",
                                                        1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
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
        MvcResult res =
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
        return json(res).get("accessToken").asString();
    }

    private String verifyAndLoginOwnerWithMfa(String email, String pendingToken) throws Exception {
        MvcResult enroll =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/enroll")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + pendingToken))
                        .andExpect(status().isOk())
                        .andReturn();
        String secret = json(enroll).get("secret").asString();
        MvcResult verify =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/verify")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pendingToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"otpCode\":\""
                                                        + TotpGenerator.generateCode(
                                                                secret, Instant.now())
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String recovery = json(verify).get("recoveryCodes").get(0).asString();
        MvcResult login =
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
                                                                recovery,
                                                                "deviceLabel",
                                                                "Test-Phone"))))
                        .andExpect(status().isOk())
                        .andReturn();
        return json(login).get("accessToken").asString();
    }

    private JsonNode json(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }
}
