package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import io.github.jvpgjava.teamgrando.training.application.port.in.WorkoutSessionUseCase;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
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
class WorkoutExecutionEndToEndIT {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CoachAssignmentRepository coachAssignmentRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private WorkoutSessionUseCase workoutSessionUseCase;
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
    void workoutExecutionSetsConcurrencyCorrectionsBolaAndOutboxEndToEnd() throws Exception {
        Instant now = Instant.now();
        Account coachA =
                createAccount("coach.exec.a@teamgrando.local", "Coach Exec A", Set.of(Role.COACH));
        Account coachB =
                createAccount("coach.exec.b@teamgrando.local", "Coach Exec B", Set.of(Role.COACH));
        Account studentA =
                createAccount("student.exec.a@teamgrando.local", "Aluno A", Set.of(Role.STUDENT));
        Account studentB =
                createAccount("student.exec.b@teamgrando.local", "Aluno B", Set.of(Role.STUDENT));

        coachAssignmentRepository.save(
                new CoachAssignment(
                        UUID.randomUUID(),
                        coachA.id(),
                        studentA.id(),
                        now.minusSeconds(60),
                        null,
                        null,
                        coachA.id(),
                        now));

        String coachAToken = loginMobile("coach.exec.a@teamgrando.local");
        String coachBToken = loginMobile("coach.exec.b@teamgrando.local");
        String studentAToken = loginMobile("student.exec.a@teamgrando.local");
        String studentBToken = loginMobile("student.exec.b@teamgrando.local");

        // Setup catalog + published plan + assignment for studentA
        UUID exerciseId =
                UUID.fromString(
                        json(mockMvc.perform(
                                                post("/api/v1/admin/exercises")
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + coachAToken)
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(
                                                                objectMapper.writeValueAsString(
                                                                        Map.of(
                                                                                "name",
                                                                                "Supino Reto",
                                                                                "muscleGroup",
                                                                                "Peito",
                                                                                "modality",
                                                                                "EXTERNAL_WEIGHT",
                                                                                "unit",
                                                                                "KG",
                                                                                "instructions",
                                                                                "Controlar"
                                                                                    + " descida"))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        UUID planId =
                UUID.fromString(
                        json(mockMvc.perform(
                                                post("/api/v1/coach/plans")
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + coachAToken)
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(
                                                                objectMapper.writeValueAsString(
                                                                        Map.of(
                                                                                "title",
                                                                                "Peito Força"))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        String draftJson =
                """
                {
                  "title": "Peito Força",
                  "days": [
                    {
                      "ordinal": 1,
                      "name": "Dia A",
                      "exercises": [
                        {
                          "exerciseId": "%s",
                          "ordinal": 1,
                          "targetSets": 3,
                          "repMin": 8,
                          "repMax": 12,
                          "restSeconds": 90
                        }
                      ]
                    }
                  ]
                }
                """
                        .formatted(exerciseId);

        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(draftJson))
                .andExpect(status().isOk());

        JsonNode publishedNode =
                json(
                        mockMvc.perform(
                                        post("/api/v1/coach/plans/{id}/publish", planId)
                                                .header(
                                                        HttpHeaders.AUTHORIZATION,
                                                        "Bearer " + coachAToken)
                                                .header(
                                                        "Idempotency-Key",
                                                        UUID.randomUUID().toString()))
                                .andExpect(status().isCreated())
                                .andReturn());
        UUID planVersionId = UUID.fromString(publishedNode.get("id").asString());
        UUID dayId = UUID.fromString(publishedNode.get("days").get(0).get("id").asString());
        UUID prescribedExerciseId =
                UUID.fromString(
                        publishedNode
                                .get("days")
                                .get(0)
                                .get("exercises")
                                .get(0)
                                .get("id")
                                .asString());

        UUID assignmentId =
                UUID.fromString(
                        json(mockMvc.perform(
                                                post("/api/v1/coach/assignments")
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + coachAToken)
                                                        .header(
                                                                "Idempotency-Key",
                                                                UUID.randomUUID().toString())
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(
                                                                objectMapper.writeValueAsString(
                                                                        Map.of(
                                                                                "studentId",
                                                                                studentA.id()
                                                                                        .toString(),
                                                                                "planVersionId",
                                                                                planVersionId
                                                                                        .toString(),
                                                                                "validFrom",
                                                                                "2026-01-01",
                                                                                "validTo",
                                                                                "2027-12-31"))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        // 1. Start session + idempotent replay by clientId
        UUID sessionClientId = UUID.randomUUID();
        MvcResult startRes =
                mockMvc.perform(
                                post("/api/v1/me/workout-sessions")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + studentAToken)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "assignmentId",
                                                                assignmentId.toString(),
                                                                "dayId",
                                                                dayId.toString(),
                                                                "clientId",
                                                                sessionClientId.toString()))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                        .andReturn();
        UUID sessionId = UUID.fromString(json(startRes).get("id").asString());

        mockMvc.perform(
                        post("/api/v1/me/workout-sessions")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "assignmentId",
                                                        assignmentId.toString(),
                                                        "dayId",
                                                        dayId.toString(),
                                                        "clientId",
                                                        sessionClientId.toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(sessionId.toString()));

        // Student B cannot access Student A's session (403)
        mockMvc.perform(
                        get("/api/v1/me/workout-sessions/{id}", sessionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isForbidden());

        // 2. Record sets (PER_SIDE 20kg -> 40kg normalized + replay + invalid negative load 422)
        UUID set1ClientId = UUID.randomUUID();
        MvcResult set1Res =
                mockMvc.perform(
                                post("/api/v1/me/workout-sessions/{id}/sets", sessionId)
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + studentAToken)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "prescribedExerciseId",
                                                                prescribedExerciseId.toString(),
                                                                "ordinal",
                                                                1,
                                                                "reps",
                                                                10,
                                                                "loadKg",
                                                                20.00,
                                                                "loadMode",
                                                                "PER_SIDE",
                                                                "rpe",
                                                                8.5,
                                                                "clientId",
                                                                set1ClientId.toString()))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.normalizedTotalLoadKg").value(40.0))
                        .andReturn();
        UUID set1Id = UUID.fromString(json(set1Res).get("id").asString());

        // Replay by clientId returns same setId
        mockMvc.perform(
                        post("/api/v1/me/workout-sessions/{id}/sets", sessionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "prescribedExerciseId",
                                                        prescribedExerciseId.toString(),
                                                        "ordinal",
                                                        1,
                                                        "reps",
                                                        10,
                                                        "loadKg",
                                                        20.00,
                                                        "loadMode",
                                                        "PER_SIDE",
                                                        "clientId",
                                                        set1ClientId.toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(set1Id.toString()));

        // Negative load returns 422
        mockMvc.perform(
                        post("/api/v1/me/workout-sessions/{id}/sets", sessionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "prescribedExerciseId",
                                                        prescribedExerciseId.toString(),
                                                        "ordinal",
                                                        2,
                                                        "reps",
                                                        10,
                                                        "loadKg",
                                                        -10,
                                                        "clientId",
                                                        UUID.randomUUID().toString()))))
                .andExpect(status().isUnprocessableContent());

        // Record temporary set 2 and delete it with If-Match (and verify stale If-Match 412)
        UUID set2Id =
                UUID.fromString(
                        json(mockMvc.perform(
                                                post(
                                                                "/api/v1/me/workout-sessions/{id}/sets",
                                                                sessionId)
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + studentAToken)
                                                        .header(
                                                                "Idempotency-Key",
                                                                UUID.randomUUID().toString())
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(
                                                                objectMapper.writeValueAsString(
                                                                        Map.of(
                                                                                "prescribedExerciseId",
                                                                                prescribedExerciseId
                                                                                        .toString(),
                                                                                "ordinal",
                                                                                2,
                                                                                "reps",
                                                                                0,
                                                                                "loadKg",
                                                                                0,
                                                                                "clientId",
                                                                                UUID.randomUUID()
                                                                                        .toString()))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        mockMvc.perform(
                        patch("/api/v1/me/workout-sessions/{id}/sets/{setId}", sessionId, set1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header(HttpHeaders.IF_MATCH, "\"9\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("reps", 12))))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        mockMvc.perform(
                        delete("/api/v1/me/workout-sessions/{id}/sets/{setId}", sessionId, set2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isNoContent());

        // 3. REAL CONCURRENT COMPLETION against PostgreSQL FOR UPDATE:
        // Two threads call completeSession with DIFFERENT idempotency keys simultaneously ->
        // exactly ONE succeeds and ONE fails with CONFLICT, and only ONE WorkoutCompleted.v1 event
        // exists!
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> f1 =
                    pool.submit(() -> {
                        ready.countDown();
                        go.await(5, TimeUnit.SECONDS);
                        try {
                            workoutSessionUseCase.completeSession(
                                    new WorkoutSessionUseCase.CompleteSessionCommand(
                                            studentA.id(),
                                            sessionId,
                                            null,
                                            "Thread 1",
                                            UUID.randomUUID(),
                                            "t-conc-1"));
                            return "OK";
                        } catch (TrainingException ex) {
                            return ex.errorCode().name();
                        }
                    });
            Future<String> f2 =
                    pool.submit(() -> {
                        ready.countDown();
                        go.await(5, TimeUnit.SECONDS);
                        try {
                            workoutSessionUseCase.completeSession(
                                    new WorkoutSessionUseCase.CompleteSessionCommand(
                                            studentA.id(),
                                            sessionId,
                                            null,
                                            "Thread 2",
                                            UUID.randomUUID(),
                                            "t-conc-2"));
                            return "OK";
                        } catch (TrainingException ex) {
                            return ex.errorCode().name();
                        }
                    });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<String> outcomes =
                    List.of(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));
            assertThat(outcomes).containsExactlyInAnyOrder("OK", "CONFLICT");
        } finally {
            pool.shutdownNow();
        }

        Long completedEventCount =
                jdbc.sql(
                                "SELECT COUNT(*) FROM infra_outbox WHERE aggregate_id = :sid AND"
                                        + " event_type = 'WorkoutCompleted.v1'")
                        .param("sid", sessionId)
                        .query(Long.class)
                        .single();
        assertThat(completedEventCount).isEqualTo(1L);

        // 4. Direct edit after COMPLETED returns 409 CONFLICT
        mockMvc.perform(
                        patch("/api/v1/me/workout-sessions/{id}/sets/{setId}", sessionId, set1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("reps", 15))))
                .andExpect(status().isConflict());

        // 5. Post-close audited correction creates revision 2 & publishes WorkoutCorrected.v1
        UUID corrKey = UUID.randomUUID();
        mockMvc.perform(
                        post("/api/v1/me/workout-sessions/{id}/corrections", sessionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header("Idempotency-Key", corrKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "reason",
                                                        "Ajuste de carga anilha",
                                                        "corrections",
                                                        List.of(
                                                                Map.of(
                                                                        "setId",
                                                                        set1Id.toString(),
                                                                        "loadKg",
                                                                        22.5))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(2));

        Long correctedEventCount =
                jdbc.sql(
                                "SELECT COUNT(*) FROM infra_outbox WHERE aggregate_id = :sid AND"
                                        + " event_type = 'WorkoutCorrected.v1'")
                        .param("sid", sessionId)
                        .query(Long.class)
                        .single();
        assertThat(correctedEventCount).isEqualTo(1L);

        // 6. Canceled session does NOT emit WorkoutCompleted.v1 and is excluded from coach default
        // history
        UUID canceledId =
                UUID.fromString(
                        json(mockMvc.perform(
                                                post("/api/v1/me/workout-sessions")
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + studentAToken)
                                                        .header(
                                                                "Idempotency-Key",
                                                                UUID.randomUUID().toString())
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(
                                                                objectMapper.writeValueAsString(
                                                                        Map.of(
                                                                                "assignmentId",
                                                                                assignmentId
                                                                                        .toString(),
                                                                                "dayId",
                                                                                dayId.toString(),
                                                                                "clientId",
                                                                                UUID.randomUUID()
                                                                                        .toString()))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        mockMvc.perform(
                        post("/api/v1/me/workout-sessions/{id}/cancel", canceledId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(Map.of("reason", "Chuva"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"));

        Long totalCompletedEvents =
                jdbc.sql(
                                "SELECT COUNT(*) FROM infra_outbox WHERE event_type ="
                                        + " 'WorkoutCompleted.v1'")
                        .query(Long.class)
                        .single();
        assertThat(totalCompletedEvents).isEqualTo(1L);

        // 7. Coach B (unlinked) gets 403; Coach A (linked) gets only COMPLETED session with
        // exercise filter
        mockMvc.perform(
                        get("/api/v1/coach/students/{id}/workout-sessions", studentA.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/coach/students/{id}/workout-sessions", studentA.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .param("exerciseId", exerciseId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(sessionId.toString()))
                .andExpect(jsonPath("$.items[0].revision").value(2))
                .andExpect(jsonPath("$.items[0].sets[0].normalizedTotalLoadKg").value(45.0));

        // Student sees session detail with revision 2 and correction history
        mockMvc.perform(
                        get("/api/v1/me/workout-sessions/{id}", sessionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.corrections.length()").value(1));

        // Student lists all own sessions
        mockMvc.perform(
                        get("/api/v1/me/workout-sessions")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));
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
