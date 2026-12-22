package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.in.OwnerBootstrapUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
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
class IdentityEndToEndIT {

    @TestConfiguration
    static class CapturingNotificationConfig {
        @Bean
        @Primary
        CapturingIdentityNotificationPort capturingIdentityNotificationPort() {
            return new CapturingIdentityNotificationPort();
        }
    }

    static class CapturingIdentityNotificationPort implements IdentityNotificationPort {
        final Map<String, String> inviteTokensByEmail = new ConcurrentHashMap<>();
        final Map<String, String> resetTokensByEmail = new ConcurrentHashMap<>();

        @Override
        public void sendInvitation(
                EmailAddress email,
                String displayName,
                UUID invitationId,
                String rawToken,
                Instant expiresAt) {
            inviteTokensByEmail.put(email.value(), rawToken);
        }

        @Override
        public void sendPasswordReset(
                EmailAddress email, String displayName, String rawToken, Instant expiresAt) {
            resetTokensByEmail.put(email.value(), rawToken);
        }

        void clear() {
            inviteTokensByEmail.clear();
            resetTokensByEmail.clear();
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private OwnerBootstrapUseCase ownerBootstrapUseCase;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private CapturingIdentityNotificationPort notificationPort;
    @Autowired private InMemoryAuthThrottleAdapter throttleAdapter;

    private ListAppender<ILoggingEvent> logAppender;

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        PostgresTestSupport.registerTestDatabaseProperties(registry);
    }

    @BeforeEach
    void resetDatabaseAndAttachLogAppender() {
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
        jdbc.sql("DELETE FROM identity_audit_event").update();
        jdbc.sql("DELETE FROM identity_privacy_request").update();
        jdbc.sql("DELETE FROM identity_consent").update();
        jdbc.sql("DELETE FROM identity_mfa_recovery_code").update();
        jdbc.sql("DELETE FROM identity_mfa_factor").update();
        jdbc.sql("DELETE FROM identity_session").update();
        jdbc.sql("DELETE FROM identity_password_reset_token").update();
        jdbc.sql("DELETE FROM identity_invitation").update();
        jdbc.sql("DELETE FROM identity_coach_assignment").update();
        jdbc.sql("DELETE FROM identity_role_assignment").update();
        jdbc.sql("DELETE FROM identity_account").update();
        notificationPort.clear();
        throttleAdapter.clearAll();

        Logger rootLogger = (Logger) LoggerFactory.getLogger("io.github.jvpgjava.teamgrando");
        logAppender = new ListAppender<>();
        logAppender.start();
        rootLogger.addAppender(logAppender);
    }

    @AfterEach
    void detachLogAppender() {
        Logger rootLogger = (Logger) LoggerFactory.getLogger("io.github.jvpgjava.teamgrando");
        rootLogger.detachAppender(logAppender);
    }

    @Test
    void endToEndIdentitySecurityAuthorizationCookiesMfaAndPrivacyWorkflow() throws Exception {
        String ownerEmail = "owner.e2e@teamgrando.io";
        String ownerPass = "OwnerMasterPassphrase!2026";
        assertThat(
                        ownerBootstrapUseCase.bootstrapOwner(
                                new OwnerBootstrapUseCase.BootstrapOwnerCommand(
                                        ownerEmail, "Owner E2E", ownerPass)))
                .isTrue();

        // 1. Owner first login (mobile transport) -> mfaEnrollmentRequired=true, admin blocked
        // until MFA enrolled
        JsonNode ownerInitialLogin = loginMobile(ownerEmail, ownerPass, null, null);
        assertThat(ownerInitialLogin.get("mfaEnrollmentRequired").asBoolean()).isTrue();
        String ownerInitialJwt = ownerInitialLogin.get("accessToken").asString();

        mockMvc.perform(
                        get("/api/v1/admin/students")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerInitialJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));

        // Enroll & verify TOTP MFA
        MvcResult enrollRes =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/enroll")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerInitialJwt))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.secret").isNotEmpty())
                        .andExpect(jsonPath("$.otpauthUri").isNotEmpty())
                        .andReturn();
        String totpSecret =
                objectMapper
                        .readTree(enrollRes.getResponse().getContentAsString())
                        .get("secret")
                        .asString();
        String totpCode = TotpGenerator.generateCode(totpSecret, Instant.now());

        MvcResult verifyRes =
                mockMvc.perform(
                                post("/api/v1/auth/mfa/verify")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + ownerInitialJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"otpCode\":\"" + totpCode + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.enabled").value(true))
                        .andExpect(jsonPath("$.recoveryCodes.length()").value(8))
                        .andReturn();
        String recoveryCode =
                objectMapper
                        .readTree(verifyRes.getResponse().getContentAsString())
                        .get("recoveryCodes")
                        .get(0)
                        .asString();

        // Owner login without OTP must fail with MFA_REQUIRED
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .header(AuthTransportHelper.CLIENT_TRANSPORT_HEADER, "mobile")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"email":"owner.e2e@teamgrando.io","password":"OwnerMasterPassphrase!2026"}
                                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));

        // Owner login with recovery code succeeds
        JsonNode ownerLogin = loginMobile(ownerEmail, ownerPass, null, recoveryCode);
        assertThat(ownerLogin.get("mfaEnrollmentRequired").asBoolean()).isFalse();
        String ownerJwt = ownerLogin.get("accessToken").asString();
        String ownerId = ownerLogin.get("accountId").asString();

        // 2. Role injection rejected (unknown fields blocked with 400)
        mockMvc.perform(
                        post("/api/v1/admin/students")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"email":"inject@teamgrando.io","displayName":"Inject","role":"OWNER"}
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        // 3. Create Student A & Student B + issue invitations
        String studentAId = createStudent(ownerJwt, "student.a@teamgrando.io", "Aluno A");
        String studentBId = createStudent(ownerJwt, "student.b@teamgrando.io", "Aluno B");
        inviteStudent(ownerJwt, studentAId);
        inviteStudent(ownerJwt, studentBId);

        String inviteTokenA = notificationPort.inviteTokensByEmail.get("student.a@teamgrando.io");
        String inviteTokenB = notificationPort.inviteTokensByEmail.get("student.b@teamgrando.io");
        assertThat(inviteTokenA).isNotBlank();
        assertThat(inviteTokenB).isNotBlank();

        // Age < 18 rejected (422)
        mockMvc.perform(
                        post("/api/v1/auth/invitations/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token":"%s",
                                          "password":"StudentAStrongPass!2026",
                                          "displayName":"Aluno A",
                                          "termsPolicyVersion":"2026-12-v1",
                                          "privacyPolicyVersion":"2026-12-v1",
                                          "age18Confirmed":false
                                        }
                                        """
                                                .formatted(inviteTokenA)))
                .andExpect(status().isUnprocessableContent());

        // Accept invitation A & B
        acceptInvitation(inviteTokenA, "StudentAStrongPass!2026", "Aluno A");
        acceptInvitation(inviteTokenB, "StudentBStrongPass!2026", "Aluno B");

        // Replay of used invitation denied (401)
        mockMvc.perform(
                        post("/api/v1/auth/invitations/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token":"%s",
                                          "password":"StudentAStrongPass!2026",
                                          "displayName":"Aluno A",
                                          "termsPolicyVersion":"2026-12-v1",
                                          "privacyPolicyVersion":"2026-12-v1",
                                          "age18Confirmed":true
                                        }
                                        """
                                                .formatted(inviteTokenA)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // 4. Web Cookie + CSRF + Origin protection on Student A login & refresh
        MvcResult webLoginRes =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"email":"student.a@teamgrando.io","password":"StudentAStrongPass!2026","deviceLabel":"Web Chrome"}
                                                """))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.refreshToken").doesNotExist())
                        .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store, private"))
                        .andReturn();
        List<String> setCookies = webLoginRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        String refreshSetCookie =
                setCookies.stream()
                        .filter(c -> c.startsWith("tg_refresh="))
                        .findFirst()
                        .orElseThrow();
        String csrfSetCookie =
                setCookies.stream()
                        .filter(c -> c.startsWith("XSRF-TOKEN="))
                        .findFirst()
                        .orElseThrow();
        assertThat(refreshSetCookie)
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
        String refreshCookieVal = extractCookieValue(refreshSetCookie);
        String csrfCookieVal = extractCookieValue(csrfSetCookie);

        // Refresh without Origin or CSRF header rejected (403)
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .cookie(
                                        new Cookie("tg_refresh", refreshCookieVal),
                                        new Cookie("XSRF-TOKEN", csrfCookieVal)))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .header(HttpHeaders.ORIGIN, "https://evil.example")
                                .header("X-XSRF-TOKEN", csrfCookieVal)
                                .cookie(
                                        new Cookie("tg_refresh", refreshCookieVal),
                                        new Cookie("XSRF-TOKEN", csrfCookieVal)))
                .andExpect(status().isForbidden());

        // Valid Origin + CSRF double-submit rotates refresh token
        MvcResult webRefreshRes =
                mockMvc.perform(
                                post("/api/v1/auth/refresh")
                                        .header(HttpHeaders.ORIGIN, "https://teamgrando.io")
                                        .header("X-XSRF-TOKEN", csrfCookieVal)
                                        .cookie(
                                                new Cookie("tg_refresh", refreshCookieVal),
                                                new Cookie("XSRF-TOKEN", csrfCookieVal)))
                        .andExpect(status().isOk())
                        .andReturn();
        String rotatedRefreshVal =
                extractCookieValue(
                        webRefreshRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                                .filter(c -> c.startsWith("tg_refresh="))
                                .findFirst()
                                .orElseThrow());
        String rotatedCsrfVal =
                extractCookieValue(
                        webRefreshRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                                .filter(c -> c.startsWith("XSRF-TOKEN="))
                                .findFirst()
                                .orElseThrow());
        String rotatedAccessJwt =
                objectMapper
                        .readTree(webRefreshRes.getResponse().getContentAsString())
                        .get("accessToken")
                        .asString();

        // Replay of OLD refresh cookie revokes ENTIRE family!
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .header(HttpHeaders.ORIGIN, "https://teamgrando.io")
                                .header("X-XSRF-TOKEN", rotatedCsrfVal)
                                .cookie(
                                        new Cookie("tg_refresh", refreshCookieVal),
                                        new Cookie("XSRF-TOKEN", rotatedCsrfVal)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // Even the newer rotated token and its JWT are now invalidated!
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .header(HttpHeaders.ORIGIN, "https://teamgrando.io")
                                .header("X-XSRF-TOKEN", rotatedCsrfVal)
                                .cookie(
                                        new Cookie("tg_refresh", rotatedRefreshVal),
                                        new Cookie("XSRF-TOKEN", rotatedCsrfVal)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + rotatedAccessJwt))
                .andExpect(status().isUnauthorized());

        // 5. Fresh logins for Student A & Student B (mobile transport) + BOLA + Privacy Request
        // Idempotency + ETag/If-Match
        JsonNode loginA =
                loginMobile("student.a@teamgrando.io", "StudentAStrongPass!2026", null, null);
        JsonNode loginB =
                loginMobile("student.b@teamgrando.io", "StudentBStrongPass!2026", null, null);
        String jwtA = loginA.get("accessToken").asString();
        String jwtB = loginB.get("accessToken").asString();
        String sessionA = loginA.get("sessionId").asString();

        // GET /me returns ETag; PATCH /me requires If-Match (412 stale/missing)
        MvcResult meRes =
                mockMvc.perform(
                                get("/api/v1/me")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                        .andExpect(status().isOk())
                        .andExpect(header().exists(HttpHeaders.ETAG))
                        .andReturn();
        String etagA = meRes.getResponse().getHeader(HttpHeaders.ETAG);

        mockMvc.perform(
                        patch("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                                .header(HttpHeaders.IF_MATCH, "\"999\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"displayName\":\"Aluno A Novo\"}"))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        mockMvc.perform(
                        patch("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                                .header(HttpHeaders.IF_MATCH, etagA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"displayName\":\"Aluno A"
                                                + " Novo\",\"timezone\":\"America/Sao_Paulo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Aluno A Novo"));

        // Privacy request idempotency + BOLA (Student B cannot read Student A's privacy request or
        // revoke Student A's session)
        UUID idemKey = UUID.randomUUID();
        MvcResult prCreated =
                mockMvc.perform(
                                post("/api/v1/me/privacy-requests")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                                        .header("Idempotency-Key", idemKey.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"requestType\":\"EXPORT\",\"reason\":\"Solicitacao"
                                                    + " LGPD\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("REQUESTED"))
                        .andReturn();
        String prId =
                objectMapper
                        .readTree(prCreated.getResponse().getContentAsString())
                        .get("id")
                        .asString();

        // Replay returns 200 with exact same ID
        mockMvc.perform(
                        post("/api/v1/me/privacy-requests")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                                .header("Idempotency-Key", idemKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"requestType\":\"EXPORT\",\"reason\":\"Solicitacao"
                                                + " LGPD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(prId));

        // Same key with different payload -> 409 IDEMPOTENCY_CONFLICT
        mockMvc.perform(
                        post("/api/v1/me/privacy-requests")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                                .header("Idempotency-Key", idemKey.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"requestType\":\"ERASURE\",\"reason\":\"Outro\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        // Student B trying to read Student A's privacy request -> 404 (no enumeration)
        mockMvc.perform(
                        get("/api/v1/me/privacy-requests/" + prId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isNotFound());
        // Student B trying to revoke Student A's session -> 404
        mockMvc.perform(
                        delete("/api/v1/me/sessions/" + sessionA)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isNotFound());
        // Student A trying to query /admin/students -> 403
        mockMvc.perform(
                        get("/api/v1/admin/students")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isForbidden());

        // 6. Coach assignment ABAC & immediate loss of access on revocation
        Account coach =
                accountRepository.save(
                        Account.createActiveWithRoles(
                                UUID.randomUUID(),
                                new EmailAddress("coach.e2e@teamgrando.io"),
                                "Coach E2E",
                                passwordHasher.hash("CoachStrongPassphrase!2026"),
                                Set.of(Role.COACH),
                                true,
                                Instant.now()));
        String coachJwt =
                loginMobile("coach.e2e@teamgrando.io", "CoachStrongPassphrase!2026", null, null)
                        .get("accessToken")
                        .asString();

        // Unlinked coach cannot access Student A
        mockMvc.perform(
                        get("/api/v1/admin/students/" + studentAId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachJwt))
                .andExpect(status().isNotFound());

        // Owner assigns Coach -> Student A
        MvcResult assignRes =
                mockMvc.perform(
                                post("/api/v1/admin/coach-assignments")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"coachId":"%s","studentId":"%s"}
                                                """
                                                        .formatted(coach.id(), studentAId)))
                        .andExpect(status().isCreated())
                        .andReturn();
        String assignmentId =
                objectMapper
                        .readTree(assignRes.getResponse().getContentAsString())
                        .get("id")
                        .asString();

        // Linked coach sees Student A, NOT Student B
        mockMvc.perform(
                        get("/api/v1/admin/students/" + studentAId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(studentAId));
        mockMvc.perform(
                        get("/api/v1/admin/students/" + studentBId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachJwt))
                .andExpect(status().isNotFound());

        // Owner revokes assignment -> coach loses access IMMEDIATELY
        mockMvc.perform(
                        delete("/api/v1/admin/coach-assignments/" + assignmentId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(
                        get("/api/v1/admin/students/" + studentAId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + coachJwt))
                .andExpect(status().isNotFound());

        // 7. Last OWNER protection & suspension revoking active tokens
        mockMvc.perform(
                        patch("/api/v1/admin/accounts/" + ownerId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER_PROTECTED"));

        // Suspend Student B -> existing JWT immediately fails
        MvcResult studentBInfo =
                mockMvc.perform(
                                get("/api/v1/admin/students/" + studentBId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                        .andExpect(status().isOk())
                        .andReturn();
        String studentBEtag = studentBInfo.getResponse().getHeader(HttpHeaders.ETAG);
        mockMvc.perform(
                        patch("/api/v1/admin/accounts/" + studentBId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                                .header(HttpHeaders.IF_MATCH, studentBEtag)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB))
                .andExpect(status().isUnauthorized());

        // 8. Generic password reset-request + real reset revokes Student A sessions
        MvcResult resetUnknown =
                mockMvc.perform(
                                post("/api/v1/auth/password/reset-request")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"email\":\"nao.existe@teamgrando.io\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        MvcResult resetKnown =
                mockMvc.perform(
                                post("/api/v1/auth/password/reset-request")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"email\":\"student.a@teamgrando.io\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertThat(resetUnknown.getResponse().getContentAsString())
                .isEqualTo(resetKnown.getResponse().getContentAsString());

        String resetTokenA = notificationPort.resetTokensByEmail.get("student.a@teamgrando.io");
        assertThat(resetTokenA).isNotBlank();
        mockMvc.perform(
                        post("/api/v1/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"token":"%s","newPassword":"StudentAResetStrong!2026"}
                                        """
                                                .formatted(resetTokenA)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA))
                .andExpect(status().isUnauthorized());

        // 9. Login throttling returns 429 + Retry-After
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(
                            post("/api/v1/auth/login")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            """
                                            {"email":"throttle@teamgrando.io","password":"WrongPassphrase!2026"}
                                            """))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"email":"throttle@teamgrando.io","password":"WrongPassphrase!2026"}
                                        """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        // 10. Assert ZERO secrets/tokens/passwords/MFA codes leaked in application logs (AC-F02-03)
        String allLogs =
                logAppender.list.stream()
                        .map(ILoggingEvent::getFormattedMessage)
                        .reduce("", (a, b) -> a + "\n" + b);
        assertThat(allLogs)
                .doesNotContain(
                        ownerPass,
                        totpSecret,
                        recoveryCode,
                        inviteTokenA,
                        resetTokenA,
                        ownerJwt,
                        jwtA,
                        refreshCookieVal);
    }

    private JsonNode loginMobile(String email, String password, String otpCode, String recoveryCode)
            throws Exception {
        StringBuilder json = new StringBuilder("{");
        json.append("\"email\":\"").append(email).append("\",");
        json.append("\"password\":\"").append(password).append("\"");
        if (otpCode != null) {
            json.append(",\"otpCode\":\"").append(otpCode).append("\"");
        }
        if (recoveryCode != null) {
            json.append(",\"recoveryCode\":\"").append(recoveryCode).append("\"");
        }
        json.append("}");

        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header(
                                                AuthTransportHelper.CLIENT_TRANSPORT_HEADER,
                                                "mobile")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json.toString()))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String createStudent(String ownerJwt, String email, String name) throws Exception {
        MvcResult res =
                mockMvc.perform(
                                post("/api/v1/admin/students")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"email":"%s","displayName":"%s"}
                                                """
                                                        .formatted(email, name)))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asString();
    }

    private void inviteStudent(String ownerJwt, String studentId) throws Exception {
        mockMvc.perform(
                        post("/api/v1/admin/students/" + studentId + "/invite")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invitationId").isNotEmpty());
    }

    private void acceptInvitation(String token, String password, String name) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/invitations/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "token":"%s",
                                          "password":"%s",
                                          "displayName":"%s",
                                          "termsPolicyVersion":"2026-12-v1",
                                          "privacyPolicyVersion":"2026-12-v1",
                                          "age18Confirmed":true
                                        }
                                        """
                                                .formatted(token, password, name)))
                .andExpect(status().isOk());
    }

    private static String extractCookieValue(String setCookieHeader) {
        String firstPart = setCookieHeader.split(";", 2)[0];
        return firstPart.substring(firstPart.indexOf('=') + 1);
    }
}
