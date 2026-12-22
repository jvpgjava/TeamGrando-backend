package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class SeasonEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private GameEconomyUseCase gameEconomyUseCase;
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
    void seasonHalfOpenWindowDenseRankTiesOptOutReversalsAndIdempotentCloseEndToEnd()
            throws Exception {
        createAccount("owner.season@teamgrando.local", "Owner Season", Set.of(Role.OWNER));
        Account sA = createAccount("student.s.a@teamgrando.local", "Aluno A", Set.of(Role.STUDENT));
        Account sB = createAccount("student.s.b@teamgrando.local", "Aluno B", Set.of(Role.STUDENT));
        Account sC = createAccount("student.s.c@teamgrando.local", "Aluno C", Set.of(Role.STUDENT));
        Account sD = createAccount("student.s.d@teamgrando.local", "Aluno D", Set.of(Role.STUDENT));

        String ownerPending = loginMobile("owner.season@teamgrando.local");
        MvcResult enroll =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/enroll")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerPending))
                        .andExpect(status().isOk())
                        .andReturn();
        String secret = json(enroll).get("secret").asString();
        MvcResult verify =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/verify")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerPending)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"otpCode\":\""
                                                        + TotpGenerator.generateCode(
                                                                secret, Instant.now())
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String recovery = json(verify).get("recoveryCodes").get(0).asString();
        String ownerToken = loginMobileWithRecovery("owner.season@teamgrando.local", recovery);

        String tokenA = loginMobile("student.s.a@teamgrando.local");
        String tokenB = loginMobile("student.s.b@teamgrando.local");
        String tokenC = loginMobile("student.s.c@teamgrando.local");
        String tokenD = loginMobile("student.s.d@teamgrando.local");

        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant startAt = now.minus(2, ChronoUnit.DAYS);
        Instant endAt = now.plus(5, ChronoUnit.DAYS);

        // 1. Student cannot create season (403); OWNER creates active season
        mockMvc.perform(
                        post("/api/v1/admin/seasons")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "code",
                                                        "NOPE",
                                                        "title",
                                                        "No",
                                                        "startAt",
                                                        startAt.toString(),
                                                        "endAt",
                                                        endAt.toString(),
                                                        "timezone",
                                                        "America/Sao_Paulo"))))
                .andExpect(status().isForbidden());

        MvcResult createRes =
                mockMvc.perform(
                                post("/api/v1/admin/seasons")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "code",
                                                                "TEMP_2026_12",
                                                                "title",
                                                                "Temporada Dezembro 2026",
                                                                "startAt",
                                                                startAt.toString(),
                                                                "endAt",
                                                                endAt.toString(),
                                                                "timezone",
                                                                "America/Sao_Paulo",
                                                                "reviewWindowHours",
                                                                48,
                                                                "ruleVersion",
                                                                1,
                                                                "rewardPolicy",
                                                                "NONE"))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andExpect(jsonPath("$.tiers.length()").value(7))
                        .andReturn();
        String seasonId = json(createRes).get("id").asString();

        // Overlapping season rejected (409)
        mockMvc.perform(
                        post("/api/v1/admin/seasons")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "code",
                                                        "TEMP_OVERLAP",
                                                        "title",
                                                        "Overlap",
                                                        "startAt",
                                                        startAt.plus(1, ChronoUnit.DAYS).toString(),
                                                        "endAt",
                                                        endAt.plus(1, ChronoUnit.DAYS).toString(),
                                                        "timezone",
                                                        "UTC"))))
                .andExpect(status().isConflict());

        // Active season rules are immutable (409)
        mockMvc.perform(
                        patch("/api/v1/admin/seasons/" + seasonId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Alteração indevida\"}"))
                .andExpect(status().isConflict());

        // 2. Opt-in with safe handles (email rejected 422); Student D opts out
        mockMvc.perform(
                        post("/api/v1/seasons/" + seasonId + "/participation")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"displayHandle\":\"student.s.a@teamgrando.local\"}"))
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(
                        post("/api/v1/seasons/" + seasonId + "/participation")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"displayHandle\":\"AtletaAlpha\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/api/v1/seasons/" + seasonId + "/participation")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"displayHandle\":\"AtletaBeta\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/api/v1/seasons/" + seasonId + "/participation")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenC)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"displayHandle\":\"AtletaGamma\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/api/v1/seasons/" + seasonId + "/participation")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenD)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"displayHandle\":\"AtletaOculto\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        delete("/api/v1/seasons/" + seasonId + "/participation")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenD))
                .andExpect(status().isNoContent());

        // 3. Award PS via real GameEconomyUseCase:
        // sA: COURSE_COMPLETED (+20 PS) at exact startAt (INCLUDED!) + COURSE_COMPLETED at exact
        // endAt (EXCLUDED!)
        // sB: COURSE_COMPLETED (+20 PS) inside window (TIES with sA!)
        // sC: WORKOUT_COMPLETED (+10 PS) inside window (dense rank 2!)
        // sD: COURSE_COMPLETED (+20 PS) inside window (opted out -> hidden from ranking!)
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        sA.id(), GameEventType.COURSE_COMPLETED, "c-start", startAt, "t-1"));
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        sA.id(), GameEventType.COURSE_COMPLETED, "c-end", endAt, "t-2"));
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        sB.id(),
                        GameEventType.COURSE_COMPLETED,
                        "c-b1",
                        startAt.plusSeconds(60),
                        "t-3"));
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        sC.id(),
                        GameEventType.WORKOUT_COMPLETED,
                        "w-c1",
                        startAt.plusSeconds(120),
                        "t-4"));
        gameEconomyUseCase.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        sD.id(),
                        GameEventType.COURSE_COMPLETED,
                        "c-d1",
                        startAt.plusSeconds(180),
                        "t-5"));

        outboxProcessor.processPendingBatch("season-worker");

        // 4. Verify dense ranking: sA & sB tie at rank 1 (20 PS), sC at rank 2 (10 PS), sD HIDDEN,
        // no email/wallet leaked!
        MvcResult page1Res =
                mockMvc.perform(
                                get("/api/v1/seasons/" + seasonId + "/ranking")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .param("limit", "2"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items.length()").value(2))
                        .andExpect(jsonPath("$.items[0].rank").value(1))
                        .andExpect(jsonPath("$.items[0].points").value(20))
                        .andExpect(jsonPath("$.items[1].rank").value(1))
                        .andExpect(jsonPath("$.items[1].points").value(20))
                        .andExpect(jsonPath("$.hasMore").value(true))
                        .andReturn();
        assertThat(page1Res.getResponse().getContentAsString())
                .doesNotContain("teamgrando.local", "availableGc", "weightKg", "AtletaOculto");
        String cursor = json(page1Res).get("nextCursor").asString();

        mockMvc.perform(
                        get("/api/v1/seasons/" + seasonId + "/ranking")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .param("cursor", cursor)
                                .param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].displayHandle").value("AtletaGamma"))
                .andExpect(jsonPath("$.items[0].rank").value(2))
                .andExpect(jsonPath("$.items[0].points").value(10))
                .andExpect(jsonPath("$.hasMore").value(false));

        // 5. Pre-close PS reversal recalculates sB score (20 -> 15 PS) before closing
        UUID sbPsEntryId =
                jdbc.sql(
                                """
                                SELECT id FROM game_ledger_entry
                                WHERE student_id = :sid AND asset_type = 'PS' AND source_id = 'c-b1'
                                """)
                        .param("sid", sB.id())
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
                                                        sbPsEntryId.toString(),
                                                        "amount",
                                                        5,
                                                        "reason",
                                                        "Ajuste pré-fechamento"))))
                .andExpect(status().isCreated());
        outboxProcessor.processPendingBatch("season-worker");

        mockMvc.perform(
                        get("/api/v1/me/seasons/" + seasonId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points").value(15))
                .andExpect(jsonPath("$.denseRank").value(2));

        // 6. Close blocked before review window without force (409); force close freezes snapshot
        // idempotently
        mockMvc.perform(
                        post("/api/v1/admin/seasons/" + seasonId + "/close")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"forceBeforeReviewWindowEnd\":false}"))
                .andExpect(status().isConflict());

        UUID closeKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/admin/seasons/" + seasonId + "/close")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", closeKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"forceBeforeReviewWindowEnd\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.season.status").value("CLOSED"))
                .andExpect(jsonPath("$.snapshotCount").value(3))
                .andExpect(jsonPath("$.idempotentReplay").value(false));

        // Replay close is idempotent
        mockMvc.perform(
                        post("/api/v1/admin/seasons/" + seasonId + "/close")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .header("Idempotency-Key", closeKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"forceBeforeReviewWindowEnd\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idempotentReplay").value(true))
                .andExpect(jsonPath("$.rewardsGrantedCount").value(0));

        outboxProcessor.processPendingBatch("season-worker");
        mockMvc.perform(
                        get("/api/v1/me/notifications")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].type").value("SEASON_CLOSED"));

        // 7. Post-close reversal records audited SEASON_POST_CLOSE_ADJUSTMENT without mutating
        // frozen snapshot
        UUID saPsEntryId =
                jdbc.sql(
                                """
                                SELECT id FROM game_ledger_entry
                                WHERE student_id = :sid AND asset_type = 'PS' AND source_id = 'c-start'
                                """)
                        .param("sid", sA.id())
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
                                                        saPsEntryId.toString(),
                                                        "amount",
                                                        5,
                                                        "reason",
                                                        "Ajuste pós-fechamento"))))
                .andExpect(status().isCreated());
        outboxProcessor.processPendingBatch("season-worker");

        // Snapshot remains frozen at 20 PS for sA, while audit records SEASON_POST_CLOSE_ADJUSTMENT
        mockMvc.perform(
                        get("/api/v1/me/seasons/" + seasonId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points").value(20))
                .andExpect(jsonPath("$.denseRank").value(1));
        Long postCloseAudits =
                jdbc.sql(
                                "SELECT COUNT(*) FROM audit_entry WHERE action ="
                                        + " 'SEASON_POST_CLOSE_ADJUSTMENT'")
                        .query(Long.class)
                        .single();
        assertThat(postCloseAudits).isEqualTo(1L);

        // Public & admin listings work
        mockMvc.perform(
                        get("/api/v1/seasons")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(
                        get("/api/v1/admin/seasons")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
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
