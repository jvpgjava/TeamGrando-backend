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
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import io.github.jvpgjava.teamgrando.progression.application.port.in.ProgressionUseCase;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
class ProgressionEndToEndIT {

    private static final Logger log = LoggerFactory.getLogger(ProgressionEndToEndIT.class);

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CoachAssignmentRepository coachAssignmentRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private OutboxProcessingUseCase outboxProcessor;
    @Autowired private ProgressionUseCase progressionUseCase;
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
    void progressionApiOutboxProjectionRebuildBolaAndBenchmarkWithExplainInPostgres()
            throws Exception {
        Instant now = Instant.now();
        Account coachA =
                createAccount("coach.prog.a@teamgrando.local", "Coach Prog A", Set.of(Role.COACH));
        Account coachB =
                createAccount("coach.prog.b@teamgrando.local", "Coach Prog B", Set.of(Role.COACH));
        Account studentA =
                createAccount(
                        "student.prog.a@teamgrando.local", "Aluno Prog A", Set.of(Role.STUDENT));
        Account studentB =
                createAccount(
                        "student.prog.b@teamgrando.local", "Aluno Prog B", Set.of(Role.STUDENT));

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

        String coachAToken = loginMobile("coach.prog.a@teamgrando.local");
        String coachBToken = loginMobile("coach.prog.b@teamgrando.local");
        String studentAToken = loginMobile("student.prog.a@teamgrando.local");
        String studentBToken = loginMobile("student.prog.b@teamgrando.local");

        // Setup exercise + published plan + assignment for studentA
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
                                                                                "Execução"
                                                                                    + " controlada"))))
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
                                                                                "Plano"
                                                                                    + " Progressão"))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        mockMvc.perform(
                        patch("/api/v1/coach/plans/{id}/draft", planId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Plano Progressão",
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
                                                  "repMax": 12
                                                }
                                              ]
                                            }
                                          ]
                                        }
                                        """
                                                .formatted(exerciseId)))
                .andExpect(status().isOk());

        JsonNode pub =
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
        UUID versionId = UUID.fromString(pub.get("id").asString());
        UUID dayId = UUID.fromString(pub.get("days").get(0).get("id").asString());
        UUID prescribedId =
                UUID.fromString(
                        pub.get("days").get(0).get("exercises").get(0).get("id").asString());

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
                                                                                versionId
                                                                                        .toString(),
                                                                                "validFrom",
                                                                                "2026-01-01",
                                                                                "validTo",
                                                                                "2027-12-31"))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        // Session 1: 3 x 10 x 40 kg = 1200 kg (+ 1 warmup excluded)
        UUID s1 =
                startCompleteSession(
                        studentAToken,
                        assignmentId,
                        dayId,
                        prescribedId,
                        Instant.parse("2026-12-01T10:00:00Z"),
                        Instant.parse("2026-12-01T11:00:00Z"),
                        10,
                        new BigDecimal("40.00"),
                        3,
                        true);

        // Session 2: 3 x 10 x 42.5 kg -> LOAD_PROGRESSION (+2.50 kg)
        UUID s2 =
                startCompleteSession(
                        studentAToken,
                        assignmentId,
                        dayId,
                        prescribedId,
                        Instant.parse("2026-12-05T10:00:00Z"),
                        Instant.parse("2026-12-05T11:00:00Z"),
                        10,
                        new BigDecimal("42.50"),
                        3,
                        false);

        // Process outbox events -> projection rebuilt idempotently
        assertThat(outboxProcessor.processPendingBatch("prog-worker")).isEqualTo(2);
        Long dailyRows =
                jdbc.sql(
                                "SELECT COUNT(*) FROM progression_exercise_daily WHERE student_id ="
                                        + " :sid")
                        .param("sid", studentA.id())
                        .query(Long.class)
                        .single();
        assertThat(dailyRows).isEqualTo(2L);

        // Verify GET /api/v1/me/progression -> 1200 kg in S1, LOAD_PROGRESSION +2.50 kg in S2
        mockMvc.perform(
                        get("/api/v1/me/progression")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .param("exerciseId", exerciseId.toString())
                                .param("from", "2026-12-01")
                                .param("to", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises.length()").value(1))
                .andExpect(jsonPath("$.exercises[0].sampleCount").value(2))
                .andExpect(jsonPath("$.exercises[0].series[0].volumeKg").value(1200.0))
                .andExpect(jsonPath("$.exercises[0].series[1].volumeKg").value(1275.0))
                .andExpect(
                        jsonPath("$.exercises[0].latestComparison.status")
                                .value("LOAD_PROGRESSION"))
                .andExpect(jsonPath("$.exercises[0].latestComparison.loadDeltaKg").value(2.5))
                .andExpect(jsonPath("$.exercises[0].personalRecords.heaviestLoadKg").value(42.5));

        // Correction on S2 updates load -> WorkoutCorrected.v1 triggers projection rebuild once
        UUID s2FirstSetId =
                jdbc.sql(
                                "SELECT id FROM training_workout_set WHERE session_id = :sid AND"
                                        + " ordinal = 1")
                        .param("sid", s2)
                        .query(UUID.class)
                        .single();
        mockMvc.perform(
                        post("/api/v1/me/workout-sessions/{id}/corrections", s2)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "reason",
                                                        "Ajuste anilha 45 kg",
                                                        "corrections",
                                                        List.of(
                                                                Map.of(
                                                                        "setId",
                                                                        s2FirstSetId.toString(),
                                                                        "loadKg",
                                                                        45.0))))))
                .andExpect(status().isCreated());
        assertThat(outboxProcessor.processPendingBatch("prog-worker")).isGreaterThanOrEqualTo(1);

        Long rebuildJobs =
                jdbc.sql("SELECT COUNT(*) FROM progression_rebuild_job WHERE student_id = :sid")
                        .param("sid", studentA.id())
                        .query(Long.class)
                        .single();
        assertThat(rebuildJobs).isEqualTo(3L);

        // Coach A (linked) sees updated heaviestLoadKg = 45.0; Coach B (unlinked) gets 403; Student
        // B sees empty own progression
        mockMvc.perform(
                        get("/api/v1/coach/students/{id}/progression", studentA.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachAToken)
                                .param("exerciseId", exerciseId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises[0].personalRecords.heaviestLoadKg").value(45.0));

        mockMvc.perform(
                        get("/api/v1/coach/students/{id}/progression", studentA.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/api/v1/me/progression")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercises.length()").value(0));

        // NFR-02 Benchmark & EXPLAIN with realistic synthetic dataset (120 sessions x 3 sets = 360
        // sets)
        seedSyntheticHistory(
                studentA.id(), assignmentId, versionId, dayId, prescribedId, exerciseId, 120);

        List<String> explainLines =
                jdbc.sql(
                                """
                                EXPLAIN (FORMAT TEXT)
                                SELECT s.id, ws.exercise_id, e.name, e.modality, s.finished_at,
                                       ws.reps, ws.load_kg, ws.load_mode, ws.duration_seconds,
                                       ws.warmup, ws.skipped
                                FROM training_workout_session s
                                JOIN training_workout_set ws
                                  ON ws.session_id = s.id AND ws.deleted_at IS NULL
                                JOIN training_exercise e
                                  ON e.id = ws.exercise_id
                                WHERE s.student_id = :studentId
                                  AND s.status = 'COMPLETED'
                                  AND s.finished_at IS NOT NULL
                                  AND ws.exercise_id = :exerciseId
                                ORDER BY s.finished_at ASC, s.id ASC, ws.ordinal ASC
                                """)
                        .param("studentId", studentA.id())
                        .param("exerciseId", exerciseId)
                        .query(String.class)
                        .list();
        assertThat(explainLines).isNotEmpty();

        // Warmup + 30 timed runs to measure real p95
        progressionUseCase.getMyProgression(
                new ProgressionUseCase.MyProgressionQuery(
                        studentA.id(),
                        exerciseId,
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2026, 12, 31)));

        List<Double> latenciesMs = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            long startNs = System.nanoTime();
            ProgressionUseCase.ProgressionOverview overview =
                    progressionUseCase.getMyProgression(
                            new ProgressionUseCase.MyProgressionQuery(
                                    studentA.id(),
                                    exerciseId,
                                    LocalDate.of(2026, 1, 1),
                                    LocalDate.of(2026, 12, 31)));
            double elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0;
            latenciesMs.add(elapsedMs);
            assertThat(overview.exercises().getFirst().sampleCount()).isEqualTo(122);
        }
        Collections.sort(latenciesMs);
        double p95Ms = latenciesMs.get((int) Math.ceil(0.95 * latenciesMs.size()) - 1);
        log.info(
                "F06_BENCHMARK_EVIDENCE dataset=122_sessions_366_sets p95Ms={} explainTop={}",
                String.format("%.2f", p95Ms),
                explainLines.getFirst());
        assertThat(p95Ms).isLessThan(300.0);
        assertThat(s1).isNotNull();
    }

    private UUID startCompleteSession(
            String token,
            UUID assignmentId,
            UUID dayId,
            UUID prescribedId,
            Instant startedAt,
            Instant finishedAt,
            int reps,
            BigDecimal loadKg,
            int workingSets,
            boolean includeWarmup)
            throws Exception {
        UUID sessionId =
                UUID.fromString(
                        json(mockMvc.perform(
                                                post("/api/v1/me/workout-sessions")
                                                        .header(
                                                                HttpHeaders.AUTHORIZATION,
                                                                "Bearer " + token)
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
                                                                                        .toString(),
                                                                                "startedAt",
                                                                                startedAt
                                                                                        .toString()))))
                                        .andExpect(status().isCreated())
                                        .andReturn())
                                .get("id")
                                .asString());

        int ordinal = 1;
        for (int i = 0; i < workingSets; i++) {
            mockMvc.perform(
                            post("/api/v1/me/workout-sessions/{id}/sets", sessionId)
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                    .header("Idempotency-Key", UUID.randomUUID().toString())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    Map.of(
                                                            "prescribedExerciseId",
                                                            prescribedId.toString(),
                                                            "ordinal",
                                                            ordinal++,
                                                            "reps",
                                                            reps,
                                                            "loadKg",
                                                            loadKg,
                                                            "loadMode",
                                                            "TOTAL",
                                                            "clientId",
                                                            UUID.randomUUID().toString()))))
                    .andExpect(status().isCreated());
        }
        if (includeWarmup) {
            mockMvc.perform(
                            post("/api/v1/me/workout-sessions/{id}/sets", sessionId)
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                    .header("Idempotency-Key", UUID.randomUUID().toString())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    Map.of(
                                                            "prescribedExerciseId",
                                                            prescribedId.toString(),
                                                            "ordinal",
                                                            ordinal,
                                                            "reps",
                                                            15,
                                                            "loadKg",
                                                            20,
                                                            "loadMode",
                                                            "TOTAL",
                                                            "warmup",
                                                            true,
                                                            "clientId",
                                                            UUID.randomUUID().toString()))))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(
                        post("/api/v1/me/workout-sessions/{id}/complete", sessionId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("finishedAt", finishedAt.toString()))))
                .andExpect(status().isOk());
        return sessionId;
    }

    private void seedSyntheticHistory(
            UUID studentId,
            UUID assignmentId,
            UUID versionId,
            UUID dayId,
            UUID prescribedId,
            UUID exerciseId,
            int sessionsCount) {
        Instant base = Instant.parse("2026-01-05T10:00:00Z");
        for (int i = 0; i < sessionsCount; i++) {
            UUID sid = UUID.randomUUID();
            Instant started = base.plusSeconds(i * 2L * 86400L);
            Instant finished = started.plusSeconds(3600L);
            OffsetDateTime sOff = started.atOffset(ZoneOffset.UTC);
            OffsetDateTime fOff = finished.atOffset(ZoneOffset.UTC);
            jdbc.sql(
                            """
                            INSERT INTO training_workout_session (
                                id, student_id, assignment_id, plan_version_id, plan_day_id, status,
                                started_at, finished_at, client_id, revision, created_at, updated_at,
                                version
                            ) VALUES (
                                :id, :studentId, :assignmentId, :versionId, :dayId, 'COMPLETED',
                                :started, :finished, :clientId, 1, :started, :finished, 1
                            )
                            """)
                    .param("id", sid)
                    .param("studentId", studentId)
                    .param("assignmentId", assignmentId)
                    .param("versionId", versionId)
                    .param("dayId", dayId)
                    .param("started", sOff)
                    .param("finished", fOff)
                    .param("clientId", UUID.randomUUID())
                    .update();

            BigDecimal load = BigDecimal.valueOf(30.0 + (i % 12) * 1.25);
            for (int ord = 1; ord <= 3; ord++) {
                jdbc.sql(
                                """
                                INSERT INTO training_workout_set (
                                    id, session_id, prescribed_exercise_id, exercise_id, ordinal,
                                    reps, load_kg, load_mode, warmup, skipped, client_id,
                                    created_at, updated_at, version
                                ) VALUES (
                                    :id, :sid, :peId, :exId, :ord,
                                    10, :load, 'TOTAL', FALSE, FALSE, :clientId,
                                    :ts, :ts, 0
                                )
                                """)
                        .param("id", UUID.randomUUID())
                        .param("sid", sid)
                        .param("peId", prescribedId)
                        .param("exId", exerciseId)
                        .param("ord", ord)
                        .param("load", load)
                        .param("clientId", UUID.randomUUID())
                        .param("ts", fOff)
                        .update();
            }
        }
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
