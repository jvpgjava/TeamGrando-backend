package io.github.jvpgjava.teamgrando.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.time.Instant;
import java.util.List;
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

@SpringBootTest(
        properties = {
            "app.nutrition.diet-plans-enabled=true",
            "app.security.policy.health-data-enabled=true"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NutritionDietPlanEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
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
    void coachCannotPrescribeNutritionistRequiresConsentBolaAndRevocationWithdrawsSharedDiet()
            throws Exception {
        Account coach =
                createAccount("coach.diet@teamgrando.local", "Coach Sem CRN", Set.of(Role.COACH));
        Account nutritionist =
                createAccount(
                        "nutri.diet@teamgrando.local",
                        "Nutri Verificada",
                        Set.of(Role.NUTRITIONIST));
        Account studentA =
                createAccount("student.diet.a@teamgrando.local", "Aluno A", Set.of(Role.STUDENT));
        Account studentB =
                createAccount("student.diet.b@teamgrando.local", "Aluno B", Set.of(Role.STUDENT));

        String coachToken = loginMobile("coach.diet@teamgrando.local");
        String nutriToken = loginMobile("nutri.diet@teamgrando.local");
        String tokenA = loginMobile("student.diet.a@teamgrando.local");
        String tokenB = loginMobile("student.diet.b@teamgrando.local");

        Map<String, Object> planBody =
                Map.of(
                        "studentId",
                        studentA.id().toString(),
                        "professionalRegistry",
                        "CRN-3 54321",
                        "title",
                        "Plano Alimentar Equilibrado v1",
                        "notes",
                        "Refeições flexíveis sem restrições extremas",
                        "validFrom",
                        "2026-12-01",
                        "validTo",
                        "2026-12-31",
                        "items",
                        List.of(
                                Map.of(
                                        "ordinal",
                                        1,
                                        "mealSlot",
                                        "BREAKFAST",
                                        "foodName",
                                        "Aveia com frutas",
                                        "amount",
                                        60,
                                        "unit",
                                        "GRAM",
                                        "energyKcal",
                                        230.0,
                                        "proteinG",
                                        10.0,
                                        "carbsG",
                                        40.0,
                                        "fatG",
                                        4.0)));

        // 1. Coach without NUTRITIONIST role CANNOT prescribe (403)
        mockMvc.perform(
                        post("/api/v1/nutritionist/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(planBody)))
                .andExpect(status().isForbidden());

        // 2. Nutritionist cannot prescribe before Student A grants HEALTH_DATA_SHARING consent
        // (403)
        mockMvc.perform(
                        post("/api/v1/nutritionist/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + nutriToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(planBody)))
                .andExpect(status().isForbidden());

        // 3. Student A grants HEALTH_DATA_SHARING consent
        mockMvc.perform(
                        post("/api/v1/me/consents")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"policyVersion\":\"2026-12-v1\",\"purpose\":\"HEALTH_DATA_SHARING\",\"choice\":\"GRANTED\"}"))
                .andExpect(status().isCreated());

        // 4. Nutritionist creates draft & publishes version 1 (idempotent)
        MvcResult draftRes =
                mockMvc.perform(
                                post("/api/v1/nutritionist/diet-plans")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + nutriToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(planBody)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("DRAFT"))
                        .andExpect(jsonPath("$.version").value(1))
                        .andReturn();
        String planId = json(draftRes).get("id").asString();

        UUID publishKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/nutritionist/diet-plans/" + planId + "/publish")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + nutriToken)
                                .header("Idempotency-Key", publishKey.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.source").value("PROFESSIONAL_PRESCRIPTION"));

        // Replay publish idempotently
        mockMvc.perform(
                        post("/api/v1/nutritionist/diet-plans/" + planId + "/publish")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + nutriToken)
                                .header("Idempotency-Key", publishKey.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        // 5. Student A reads own published diet plan & sees neutral reference in summary; Student B
        // sees empty list
        mockMvc.perform(
                        get("/api/v1/me/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietPlansEnabled").value(true))
                .andExpect(jsonPath("$.healthDataSharingGranted").value(true))
                .andExpect(jsonPath("$.plans.length()").value(1))
                .andExpect(jsonPath("$.plans[0].professionalRegistry").value("CRN-3 54321"));

        mockMvc.perform(
                        get("/api/v1/me/nutrition-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .param("date", "2026-12-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDietPlanReference.version").value(1))
                .andExpect(jsonPath("$.activeDietPlanReference.energyKcal").value(230.0));

        mockMvc.perform(
                        get("/api/v1/me/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plans.length()").value(0));

        // 6. Student A revokes HEALTH_DATA_SHARING -> shared diet plans immediately withdrawn &
        // summary hides reference
        mockMvc.perform(
                        post("/api/v1/me/consents")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"policyVersion\":\"2026-12-v1\",\"purpose\":\"HEALTH_DATA_SHARING\",\"choice\":\"REVOKED\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/v1/me/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthDataSharingGranted").value(false))
                .andExpect(jsonPath("$.plans.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/me/nutrition-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .param("date", "2026-12-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDietPlanReference").doesNotExist());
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
