package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

@SpringBootTest(properties = "app.security.policy.health-data-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HealthSharedSummaryEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CoachAssignmentRepository coachAssignmentRepository;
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
    void granularFieldSharingBolaAuditAndImmediateConsentRevocationEndToEnd() throws Exception {
        Instant now = Instant.now();
        Account coachA =
                createAccount("coach.sh.a@teamgrando.local", "Coach Linked", Set.of(Role.COACH));
        Account coachB =
                createAccount("coach.sh.b@teamgrando.local", "Coach Unlinked", Set.of(Role.COACH));
        Account nutri =
                createAccount("nutri.sh@teamgrando.local", "Nutri", Set.of(Role.NUTRITIONIST));
        Account student =
                createAccount("student.sh@teamgrando.local", "Aluno Shared", Set.of(Role.STUDENT));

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

        String coachAToken = loginMobile("coach.sh.a@teamgrando.local");
        String coachBToken = loginMobile("coach.sh.b@teamgrando.local");
        String nutriToken = loginMobile("nutri.sh@teamgrando.local");
        String studentToken = loginMobile("student.sh@teamgrando.local");

        // Student records measurement sharing ONLY WEIGHT_KG (keeping bodyFatPct & waistCm private)
        MvcResult measRes =
                mockMvc.perform(
                                post("/api/v1/me/measurements")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "takenAt",
                                                                "2026-12-20T11:00:00Z",
                                                                "weightKg",
                                                                74.5,
                                                                "bodyFatPct",
                                                                17.0,
                                                                "waistCm",
                                                                81.0,
                                                                "method",
                                                                "BIOIMPEDANCE",
                                                                "sharedFields",
                                                                List.of("WEIGHT_KG"),
                                                                "note",
                                                                "Nota privada confidencial"))))
                        .andExpect(status().isCreated())
                        .andReturn();
        String measId = json(measRes).get("id").asString();

        // 1. Before HEALTH_DATA_SHARING consent -> linked Coach A gets 403
        mockMvc.perform(
                        get("/api/v1/coach/students/" + student.id() + "/shared-health-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken))
                .andExpect(status().isForbidden());

        // 2. Student grants HEALTH_DATA_SHARING consent
        mockMvc.perform(
                        post("/api/v1/me/consents")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"policyVersion\":\"2026-12-v1\",\"purpose\":\"HEALTH_DATA_SHARING\",\"choice\":\"GRANTED\"}"))
                .andExpect(status().isCreated());

        // 3. Unlinked Coach B still gets 403
        mockMvc.perform(
                        get("/api/v1/coach/students/" + student.id() + "/shared-health-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken))
                .andExpect(status().isForbidden());

        // 4. Linked Coach A sees ONLY WEIGHT_KG (bodyFatPct, waistCm, and private note are NEVER
        // exposed!)
        MvcResult sharedRes =
                mockMvc.perform(
                                get("/api/v1/coach/students/"
                                                + student.id()
                                                + "/shared-health-summary")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                        .param("from", "2026-12-01")
                                        .param("to", "2026-12-31"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.sampleCount").value(1))
                        .andExpect(jsonPath("$.authorizedFieldsPresent[0]").value("WEIGHT_KG"))
                        .andExpect(jsonPath("$.points[0].weightKg").value(74.5))
                        .andExpect(jsonPath("$.points[0].bodyFatPct").doesNotExist())
                        .andExpect(jsonPath("$.points[0].waistCm").doesNotExist())
                        .andReturn();
        assertThat(sharedRes.getResponse().getContentAsString())
                .doesNotContain("Nota privada confidencial");

        // Nutritionist also authorized and audited
        mockMvc.perform(
                        get("/api/v1/coach/students/" + student.id() + "/shared-health-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + nutriToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sampleCount").value(1));

        Long auditCount =
                jdbc.sql(
                                "SELECT COUNT(*) FROM audit_entry WHERE action ="
                                        + " 'HEALTH_SHARED_SUMMARY_VIEWED'")
                        .query(Long.class)
                        .single();
        assertThat(auditCount).isEqualTo(2L);

        // 5. Student clears sharedFields on measurement -> Coach A sees 0 shared points
        mockMvc.perform(
                        patch("/api/v1/me/measurements/" + measId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"sharedFields\":[]}"))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/coach/students/" + student.id() + "/shared-health-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sampleCount").value(0));

        // 6. Student revokes HEALTH_DATA_SHARING -> immediate 403
        mockMvc.perform(
                        post("/api/v1/me/consents")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"policyVersion\":\"2026-12-v1\",\"purpose\":\"HEALTH_DATA_SHARING\",\"choice\":\"REVOKED\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/v1/coach/students/" + student.id() + "/shared-health-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken))
                .andExpect(status().isForbidden());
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
