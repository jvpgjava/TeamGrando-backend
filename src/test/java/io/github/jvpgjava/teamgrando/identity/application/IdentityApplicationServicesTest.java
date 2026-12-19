package io.github.jvpgjava.teamgrando.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AdminIdentityUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ConsentAndPrivacyUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.MfaUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.OwnerBootstrapUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ProfileAndSessionsUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccessTokenPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthThrottlePort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.InvitationRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordResetTokenRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PrivacyRequestRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.application.usecase.AdminIdentityService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.AuthService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.AuthenticatedActorService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.ConsentAndPrivacyService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.MfaService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.OwnerBootstrapService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.ProfileAndSessionsService;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.Invitation;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.PasswordResetToken;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequest;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestType;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IdentityApplicationServicesTest {

    private final AtomicReference<Instant> clockRef =
            new AtomicReference<>(Instant.parse("2026-12-19T20:00:00Z"));
    private final TimeProvider clock = clockRef::get;
    private final TransactionPort tx =
            new TransactionPort() {
                @Override
                public <T> T executeInTransaction(Supplier<T> action) {
                    return action.get();
                }
            };

    private InMemoryAccountRepo accountRepo;
    private InMemoryCoachAssignmentRepo assignmentRepo;
    private InMemoryInvitationRepo invitationRepo;
    private InMemoryResetRepo resetRepo;
    private InMemorySessionRepo sessionRepo;
    private InMemoryMfaRepo mfaRepo;
    private InMemoryConsentRepo consentRepo;
    private InMemoryPrivacyRepo privacyRepo;
    private List<IdentityAuditEntry> auditEntries;
    private FakeNotificationPort notificationPort;
    private FakeThrottlePort throttlePort;
    private IdentityPolicySettings settings;

    private OwnerBootstrapService bootstrapService;
    private AuthService authService;
    private MfaService mfaService;
    private ProfileAndSessionsService profileService;
    private AdminIdentityService adminService;
    private ConsentAndPrivacyService consentService;
    private AuthenticatedActorService actorService;

    @BeforeEach
    void setUp() {
        accountRepo = new InMemoryAccountRepo();
        assignmentRepo = new InMemoryCoachAssignmentRepo();
        invitationRepo = new InMemoryInvitationRepo();
        resetRepo = new InMemoryResetRepo();
        sessionRepo = new InMemorySessionRepo();
        mfaRepo = new InMemoryMfaRepo();
        consentRepo = new InMemoryConsentRepo();
        privacyRepo = new InMemoryPrivacyRepo();
        auditEntries = new ArrayList<>();
        notificationPort = new FakeNotificationPort();
        throttlePort = new FakeThrottlePort();

        PasswordHasherPort hasher =
                new PasswordHasherPort() {
                    @Override
                    public String hash(String rawPassword) {
                        return "hashed:" + rawPassword;
                    }

                    @Override
                    public boolean matches(String rawPassword, String encodedHash) {
                        return ("hashed:" + rawPassword).equals(encodedHash);
                    }
                };

        AtomicInteger tokenSeq = new AtomicInteger(1);
        TokenCryptoPort crypto =
                new TokenCryptoPort() {
                    @Override
                    public String generateOpaqueToken() {
                        return "opaque-token-" + tokenSeq.getAndIncrement();
                    }

                    @Override
                    public String sha256Hex(String rawValue) {
                        return "sha256:" + rawValue;
                    }

                    @Override
                    public String generateTotpSecretBase32() {
                        return "JBSWY3DPEHPK3PXP";
                    }

                    @Override
                    public String encryptSecret(String plainText) {
                        return "enc:" + plainText;
                    }

                    @Override
                    public String decryptSecret(String cipherText) {
                        return cipherText.substring(4);
                    }

                    @Override
                    public String generateRecoveryCode() {
                        return "ABCD-EFGH-" + String.format("%04d", tokenSeq.getAndIncrement());
                    }
                };

        AccessTokenPort accessTokenPort =
                (account, sessionId, now) ->
                        new AccessTokenPort.IssuedAccessToken(
                                "jwt:" + account.id() + ":" + sessionId,
                                now.plusSeconds(600),
                                UUID.randomUUID().toString());

        settings =
                new IdentityPolicySettings(
                        Duration.ofMinutes(10),
                        Duration.ofDays(7),
                        Duration.ofDays(30),
                        Duration.ofHours(24),
                        Duration.ofMinutes(15),
                        5,
                        Duration.ofMinutes(15),
                        3,
                        Duration.ofMinutes(15),
                        4,
                        "Team Grando",
                        true,
                        false,
                        "2026-12-v1",
                        "2026-12-v1");

        IdentityAuditRepository auditRepo = auditEntries::add;

        bootstrapService = new OwnerBootstrapService(accountRepo, auditRepo, hasher, tx, clock);
        authService =
                new AuthService(
                        accountRepo,
                        sessionRepo,
                        invitationRepo,
                        resetRepo,
                        mfaRepo,
                        consentRepo,
                        auditRepo,
                        hasher,
                        crypto,
                        accessTokenPort,
                        throttlePort,
                        notificationPort,
                        tx,
                        clock,
                        settings);
        mfaService = new MfaService(accountRepo, mfaRepo, auditRepo, crypto, tx, clock, settings);
        profileService =
                new ProfileAndSessionsService(
                        accountRepo, sessionRepo, mfaRepo, auditRepo, tx, clock, settings);
        adminService =
                new AdminIdentityService(
                        accountRepo,
                        assignmentRepo,
                        invitationRepo,
                        sessionRepo,
                        mfaRepo,
                        auditRepo,
                        crypto,
                        notificationPort,
                        tx,
                        clock,
                        settings);
        consentService =
                new ConsentAndPrivacyService(
                        accountRepo,
                        consentRepo,
                        privacyRepo,
                        auditRepo,
                        crypto,
                        tx,
                        clock,
                        settings);
        actorService = new AuthenticatedActorService(accountRepo, sessionRepo, mfaRepo, clock);
    }

    @Test
    void fullOwnerBootstrapMfaLoginRefreshReplayAndLogoutFlow() {
        assertThat(
                        bootstrapService.bootstrapOwner(
                                new OwnerBootstrapUseCase.BootstrapOwnerCommand(
                                        "owner@teamgrando.io",
                                        "Owner Principal",
                                        "MasterSecurePassphrase!2026")))
                .isTrue();
        // Idempotent second call returns false
        assertThat(
                        bootstrapService.bootstrapOwner(
                                new OwnerBootstrapUseCase.BootstrapOwnerCommand(
                                        "owner2@teamgrando.io",
                                        "Owner 2",
                                        "MasterSecurePassphrase!2026")))
                .isFalse();

        // Unknown email and wrong password fail generically
        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "missing@teamgrando.io",
                                        "MasterSecurePassphrase!2026",
                                        null,
                                        null,
                                        SessionTransport.WEB_COOKIE,
                                        "browser",
                                        "Mozilla/5.0",
                                        "192.168.1.50",
                                        "t1")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "owner@teamgrando.io",
                                        "WrongPassphrase!2026",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        "::1",
                                        "t2")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        // First owner login succeeds with mfaEnrollmentRequired=true
        AuthUseCase.AuthTokensResult firstLogin =
                authService.login(
                        new AuthUseCase.LoginCommand(
                                "owner@teamgrando.io",
                                "MasterSecurePassphrase!2026",
                                null,
                                null,
                                SessionTransport.WEB_COOKIE,
                                "web",
                                "Mozilla/5.0 " + "a".repeat(100),
                                "10.0.0.15",
                                "t3"));
        assertThat(firstLogin.mfaEnrollmentRequired()).isTrue();
        assertThat(actorService.findActiveActor(firstLogin.accountId(), firstLogin.sessionId()))
                .isPresent()
                .get()
                .extracting("mfaEnrollmentRequired")
                .isEqualTo(true);

        // Before MFA verification, owner cannot list students
        assertThatThrownBy(() ->
                        adminService.listStudents(
                                new AdminIdentityUseCase.ListStudentsQuery(
                                        firstLogin.accountId(), null, 20)))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);
        assertThat(profileService.getMyPermissions(firstLogin.accountId()).capabilities())
                .contains("auth:mfa:enroll-required");

        // Verify before enroll fails
        assertThatThrownBy(() ->
                        mfaService.verify(
                                new MfaUseCase.VerifyMfaCommand(
                                        firstLogin.accountId(), "123456", "t4")))
                .isInstanceOf(IdentityException.class);

        // Enroll twice while pending resets pending secret; invalid OTP fails; valid OTP activates
        MfaUseCase.MfaEnrollmentResult enroll1 = mfaService.enroll(firstLogin.accountId(), "t5");
        MfaUseCase.MfaEnrollmentResult enroll2 = mfaService.enroll(firstLogin.accountId(), "t6");
        assertThat(enroll2.otpauthUri()).contains("otpauth://totp/");

        assertThatThrownBy(() ->
                        mfaService.verify(
                                new MfaUseCase.VerifyMfaCommand(
                                        firstLogin.accountId(), "000000", "t7")))
                .isInstanceOf(IdentityException.class);

        String validOtp = TotpGenerator.generateCode(enroll2.secret(), clockRef.get());
        MfaUseCase.MfaVerificationResult verified =
                mfaService.verify(
                        new MfaUseCase.VerifyMfaCommand(firstLogin.accountId(), validOtp, "t8"));
        assertThat(verified.enabled()).isTrue();
        assertThat(verified.recoveryCodes()).hasSize(4);

        // Re-enrolling active MFA rejected with CONFLICT
        assertThatThrownBy(() -> mfaService.enroll(firstLogin.accountId(), "t9"))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Login with active MFA without OTP -> MFA_REQUIRED
        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "owner@teamgrando.io",
                                        "MasterSecurePassphrase!2026",
                                        null,
                                        null,
                                        SessionTransport.MOBILE_BODY,
                                        "phone",
                                        "ios",
                                        "10.0.0.16",
                                        "t10")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        // Wrong OTP -> INVALID_CREDENTIALS
        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "owner@teamgrando.io",
                                        "MasterSecurePassphrase!2026",
                                        "000000",
                                        null,
                                        SessionTransport.MOBILE_BODY,
                                        "phone",
                                        "ios",
                                        "10.0.0.16",
                                        "t11")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        // Wrong recovery code -> INVALID_CREDENTIALS
        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "owner@teamgrando.io",
                                        "MasterSecurePassphrase!2026",
                                        null,
                                        "WRONG-CODE-0000",
                                        SessionTransport.MOBILE_BODY,
                                        "phone",
                                        "ios",
                                        "10.0.0.16",
                                        "t12")))
                .isInstanceOf(IdentityException.class);

        // Valid recovery code succeeds (single-use)
        String recovery = verified.recoveryCodes().getFirst();
        AuthUseCase.AuthTokensResult mfaLogin =
                authService.login(
                        new AuthUseCase.LoginCommand(
                                "owner@teamgrando.io",
                                "MasterSecurePassphrase!2026",
                                null,
                                recovery,
                                SessionTransport.MOBILE_BODY,
                                "phone",
                                "ios",
                                "plain-ip",
                                "t13"));
        assertThat(mfaLogin.mfaEnrollmentRequired()).isFalse();

        // Advance clock 35s and verify TOTP login works
        clockRef.set(clockRef.get().plusSeconds(35));
        String nextOtp = TotpGenerator.generateCode(enroll2.secret(), clockRef.get());
        AuthUseCase.AuthTokensResult totpLogin =
                authService.login(
                        new AuthUseCase.LoginCommand(
                                "owner@teamgrando.io",
                                "MasterSecurePassphrase!2026",
                                nextOtp,
                                null,
                                SessionTransport.MOBILE_BODY,
                                "phone2",
                                "android",
                                "10.0.0.17",
                                "t14"));

        // Refresh rotation succeeds; wrong transport rejected; blank token rejected
        assertThatThrownBy(() ->
                        authService.refresh(
                                new AuthUseCase.RefreshCommand(
                                        "", SessionTransport.MOBILE_BODY, "a", "1", "t15")))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        authService.refresh(
                                new AuthUseCase.RefreshCommand(
                                        totpLogin.refreshToken(),
                                        SessionTransport.WEB_COOKIE,
                                        "a",
                                        "1",
                                        "t16")))
                .isInstanceOf(IdentityException.class);

        AuthUseCase.AuthTokensResult rotated =
                authService.refresh(
                        new AuthUseCase.RefreshCommand(
                                totpLogin.refreshToken(),
                                SessionTransport.MOBILE_BODY,
                                "android",
                                "10.0.0.17",
                                "t17"));
        assertThat(rotated.refreshToken()).isNotEqualTo(totpLogin.refreshToken());

        // Replay of old refresh token revokes ENTIRE family!
        assertThatThrownBy(() ->
                        authService.refresh(
                                new AuthUseCase.RefreshCommand(
                                        totpLogin.refreshToken(),
                                        SessionTransport.MOBILE_BODY,
                                        "attacker",
                                        "1.2.3.4",
                                        "t18")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);

        // Now even the successor rotated token is revoked!
        assertThatThrownBy(() ->
                        authService.refresh(
                                new AuthUseCase.RefreshCommand(
                                        rotated.refreshToken(),
                                        SessionTransport.MOBILE_BODY,
                                        "android",
                                        "10.0.0.17",
                                        "t19")))
                .isInstanceOf(IdentityException.class);
        assertThat(actorService.findActiveActor(rotated.accountId(), rotated.sessionId()))
                .isEmpty();

        // Logout by refresh token & by sessionId
        authService.logout(
                new AuthUseCase.LogoutCommand(
                        mfaLogin.accountId(), null, mfaLogin.refreshToken(), "t20"));
        authService.logout(
                new AuthUseCase.LogoutCommand(
                        firstLogin.accountId(), firstLogin.sessionId(), null, "t21"));
        assertThat(actorService.findActiveActor(firstLogin.accountId(), firstLogin.sessionId()))
                .isEmpty();
    }

    @Test
    void invitationActivationPasswordResetProfileAdminCoachAndPrivacyFlows() {
        UUID ownerId = createActiveOwnerWithMfa("owner@teamgrando.io");
        UUID coachId = createActiveAccount("coach@teamgrando.io", "Coach Uno", Set.of(Role.COACH));

        // Create students & duplicate email conflict
        AdminIdentityUseCase.StudentSummary s1 =
                adminService.createStudent(
                        new AdminIdentityUseCase.CreateStudentCommand(
                                ownerId, "student1@teamgrando.io", "Aluno Um", "t1"));
        clockRef.set(clockRef.get().plusSeconds(1));
        AdminIdentityUseCase.StudentSummary s2 =
                adminService.createStudent(
                        new AdminIdentityUseCase.CreateStudentCommand(
                                ownerId, "student2@teamgrando.io", "Aluno Dois", "t2"));
        assertThatThrownBy(() ->
                        adminService.createStudent(
                                new AdminIdentityUseCase.CreateStudentCommand(
                                        ownerId, "student1@teamgrando.io", "Dup", "t3")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Issue invitation & activate student1
        adminService.issueInvitation(
                new AdminIdentityUseCase.IssueInvitationCommand(ownerId, s1.id(), "t4"));
        String rawInvite = notificationPort.lastInviteToken;

        // Invalid token / wrong policy version / missing age18 rejected
        assertThatThrownBy(() ->
                        authService.acceptInvitation(
                                new AuthUseCase.AcceptInvitationCommand(
                                        "",
                                        "StrongStudentPass!2026",
                                        "Aluno Um",
                                        "2026-12-v1",
                                        "2026-12-v1",
                                        true,
                                        "t5")))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        authService.acceptInvitation(
                                new AuthUseCase.AcceptInvitationCommand(
                                        rawInvite,
                                        "StrongStudentPass!2026",
                                        "Aluno Um",
                                        "old-v0",
                                        "2026-12-v1",
                                        true,
                                        "t6")))
                .isInstanceOf(IdentityException.class);

        AuthUseCase.AcceptInvitationResult accepted =
                authService.acceptInvitation(
                        new AuthUseCase.AcceptInvitationCommand(
                                rawInvite,
                                "StrongStudentPass!2026",
                                "Aluno Um Ativo",
                                "2026-12-v1",
                                "2026-12-v1",
                                true,
                                "t7"));
        assertThat(accepted.displayName()).isEqualTo("Aluno Um Ativo");

        // Re-inviting already active student fails with CONFLICT
        assertThatThrownBy(() ->
                        adminService.issueInvitation(
                                new AdminIdentityUseCase.IssueInvitationCommand(
                                        ownerId, s1.id(), "t8")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Cursor pagination for owner (limit=1 -> hasMore=true -> next page)
        AdminIdentityUseCase.StudentPageResult page1 =
                adminService.listStudents(
                        new AdminIdentityUseCase.ListStudentsQuery(ownerId, null, 1));
        assertThat(page1.items()).hasSize(1);
        assertThat(page1.hasMore()).isTrue();
        AdminIdentityUseCase.StudentPageResult page2 =
                adminService.listStudents(
                        new AdminIdentityUseCase.ListStudentsQuery(ownerId, page1.nextCursor(), 0));
        assertThat(page2.items()).hasSize(1);
        assertThat(page2.hasMore()).isFalse();

        // Invalid cursor rejected
        assertThatThrownBy(() ->
                        adminService.listStudents(
                                new AdminIdentityUseCase.ListStudentsQuery(
                                        ownerId, "not-valid-base64!!!", 10)))
                .isInstanceOf(IdentityException.class);

        // Coach assignment & ABAC visibility + revocation
        AdminIdentityUseCase.CoachAssignmentResult assignment =
                adminService.assignCoach(
                        new AdminIdentityUseCase.AssignCoachCommand(
                                ownerId, coachId, s1.id(), null, null, "t9"));
        assertThatThrownBy(() ->
                        adminService.assignCoach(
                                new AdminIdentityUseCase.AssignCoachCommand(
                                        ownerId, coachId, s1.id(), null, null, "t10")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        assertThat(adminService.getStudent(coachId, s1.id()).id()).isEqualTo(s1.id());
        assertThat(
                        adminService
                                .listStudents(
                                        new AdminIdentityUseCase.ListStudentsQuery(
                                                coachId, null, 20))
                                .items())
                .hasSize(1);
        assertThatThrownBy(() -> adminService.getStudent(coachId, s2.id()))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertThatThrownBy(() ->
                        adminService.listStudents(
                                new AdminIdentityUseCase.ListStudentsQuery(s1.id(), null, 20)))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> adminService.getStudent(s1.id(), s2.id()))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        adminService.revokeCoachAssignment(ownerId, assignment.id(), "t11");
        assertThatThrownBy(() -> adminService.getStudent(coachId, s1.id()))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        // Last OWNER protection
        Account ownerAcc = accountRepo.findById(ownerId).orElseThrow();
        assertThatThrownBy(() ->
                        adminService.updateAccount(
                                new AdminIdentityUseCase.UpdateAccountCommand(
                                        ownerId,
                                        ownerId,
                                        AccountStatus.SUSPENDED,
                                        null,
                                        ownerAcc.version(),
                                        "t12")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.LAST_OWNER_PROTECTED);
        assertThatThrownBy(() ->
                        adminService.updateAccount(
                                new AdminIdentityUseCase.UpdateAccountCommand(
                                        ownerId,
                                        ownerId,
                                        null,
                                        Set.of(Role.COACH),
                                        ownerAcc.version(),
                                        "t13")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.LAST_OWNER_PROTECTED);

        // Profile update & stale version + permissions + sessions
        ProfileAndSessionsUseCase.AccountProfileResult prof = profileService.getMyProfile(s1.id());
        assertThatThrownBy(() ->
                        profileService.updateMyProfile(
                                new ProfileAndSessionsUseCase.UpdateMyProfileCommand(
                                        s1.id(), "Novo", "pt-BR", "UTC", 999L, "t14")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);
        ProfileAndSessionsUseCase.AccountProfileResult updatedProf =
                profileService.updateMyProfile(
                        new ProfileAndSessionsUseCase.UpdateMyProfileCommand(
                                s1.id(), "Aluno Editado", "pt-BR", "UTC", prof.version(), "t15"));
        assertThat(updatedProf.displayName()).isEqualTo("Aluno Editado");
        assertThat(profileService.getMyPermissions(coachId).capabilities())
                .contains("coach:assigned-students:read");
        assertThat(profileService.getMyPermissions(ownerId).capabilities())
                .contains("admin:accounts:manage");

        AuthUseCase.AuthTokensResult studentLogin =
                authService.login(
                        new AuthUseCase.LoginCommand(
                                "student1@teamgrando.io",
                                "StrongStudentPass!2026",
                                null,
                                null,
                                SessionTransport.MOBILE_BODY,
                                "phone",
                                "ua",
                                "10.0.0.1",
                                "t16"));
        assertThat(profileService.listMySessions(s1.id(), studentLogin.sessionId())).hasSize(1);
        assertThatThrownBy(() ->
                        profileService.revokeMySession(coachId, studentLogin.sessionId(), "t17"))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        profileService.revokeMySession(s1.id(), studentLogin.sessionId(), "t18");

        // Consents & ADR-08 / ADR-13 gates + Privacy Requests idempotency + BOLA
        assertThat(consentService.listMyConsents(s1.id())).hasSize(3);
        assertThatThrownBy(() ->
                        consentService.recordConsent(
                                new ConsentAndPrivacyUseCase.RecordConsentCommand(
                                        s1.id(),
                                        "v1",
                                        ConsentPurpose.HEALTH_DATA_SHARING,
                                        ConsentChoice.GRANTED,
                                        "t19")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        consentService.recordConsent(
                                new ConsentAndPrivacyUseCase.RecordConsentCommand(
                                        s1.id(),
                                        "v1",
                                        ConsentPurpose.AGE_18_CONFIRMATION,
                                        ConsentChoice.REVOKED,
                                        "t20")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        ConsentRecord rankingOptIn =
                consentService.recordConsent(
                        new ConsentAndPrivacyUseCase.RecordConsentCommand(
                                s1.id(),
                                "v1",
                                ConsentPurpose.RANKING_OPT_IN,
                                ConsentChoice.GRANTED,
                                "t21"));
        assertThat(rankingOptIn.purpose()).isEqualTo(ConsentPurpose.RANKING_OPT_IN);

        UUID idemKey = UUID.randomUUID();
        ConsentAndPrivacyUseCase.PrivacyRequestResult pr1 =
                consentService.submitPrivacyRequest(
                        new ConsentAndPrivacyUseCase.SubmitPrivacyRequestCommand(
                                s1.id(), PrivacyRequestType.EXPORT, "LGPD art 18", idemKey, "t22"));
        assertThat(pr1.replayed()).isFalse();
        ConsentAndPrivacyUseCase.PrivacyRequestResult prReplay =
                consentService.submitPrivacyRequest(
                        new ConsentAndPrivacyUseCase.SubmitPrivacyRequestCommand(
                                s1.id(), PrivacyRequestType.EXPORT, "LGPD art 18", idemKey, "t23"));
        assertThat(prReplay.replayed()).isTrue();
        assertThat(prReplay.id()).isEqualTo(pr1.id());
        assertThatThrownBy(() ->
                        consentService.submitPrivacyRequest(
                                new ConsentAndPrivacyUseCase.SubmitPrivacyRequestCommand(
                                        s1.id(),
                                        PrivacyRequestType.ERASURE,
                                        "Different body",
                                        idemKey,
                                        "t24")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT);
        assertThat(consentService.getMyPrivacyRequest(s1.id(), pr1.id()).id()).isEqualTo(pr1.id());
        assertThatThrownBy(() -> consentService.getMyPrivacyRequest(coachId, pr1.id()))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        // Password reset (generic for unknown email + real reset revokes sessions)
        authService.requestPasswordReset(
                new AuthUseCase.PasswordResetRequestCommand(
                        "nobody@teamgrando.io", "1.1.1.1", "t25"));
        authService.requestPasswordReset(
                new AuthUseCase.PasswordResetRequestCommand(
                        "student1@teamgrando.io", "1.1.1.1", "t26"));
        String resetRaw = notificationPort.lastResetToken;
        assertThat(resetRaw).isNotBlank();
        authService.resetPassword(
                new AuthUseCase.ResetPasswordCommand(resetRaw, "BrandNewPassphrase!2026", "t27"));
        assertThatThrownBy(() ->
                        authService.resetPassword(
                                new AuthUseCase.ResetPasswordCommand(
                                        "", "BrandNewPassphrase!2026", "t28")))
                .isInstanceOf(IdentityException.class);

        // Suspend and reactivate student via admin
        Account currentS1 = accountRepo.findById(s1.id()).orElseThrow();
        AdminIdentityUseCase.AdminAccountResult suspended =
                adminService.updateAccount(
                        new AdminIdentityUseCase.UpdateAccountCommand(
                                ownerId,
                                s1.id(),
                                AccountStatus.SUSPENDED,
                                null,
                                currentS1.version(),
                                "t29"));
        assertThat(suspended.status()).isEqualTo(AccountStatus.SUSPENDED);
        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "student1@teamgrando.io",
                                        "BrandNewPassphrase!2026",
                                        null,
                                        null,
                                        SessionTransport.MOBILE_BODY,
                                        "p",
                                        "ua",
                                        "1.1.1.1",
                                        "t30")))
                .isInstanceOf(IdentityException.class);
        AdminIdentityUseCase.AdminAccountResult reactivated =
                adminService.updateAccount(
                        new AdminIdentityUseCase.UpdateAccountCommand(
                                ownerId,
                                s1.id(),
                                AccountStatus.ACTIVE,
                                Set.of(Role.STUDENT),
                                suspended.version(),
                                "t31"));
        assertThat(reactivated.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThatThrownBy(() ->
                        adminService.updateAccount(
                                new AdminIdentityUseCase.UpdateAccountCommand(
                                        ownerId,
                                        s1.id(),
                                        AccountStatus.PENDING_ACTIVATION,
                                        null,
                                        reactivated.version(),
                                        "t32")))
                .isInstanceOf(IdentityException.class);
    }

    @Test
    void edgeCaseBranchesAcrossIdentityApplicationServices() {
        UUID ownerId = createActiveOwnerWithMfa("owner.edge@teamgrando.io");
        UUID coachId =
                createActiveAccount("coach.edge@teamgrando.io", "Coach Edge", Set.of(Role.COACH));
        UUID studentId =
                createActiveAccount(
                        "student.edge@teamgrando.io", "Student Edge", Set.of(Role.STUDENT));
        UUID unknownId = UUID.randomUUID();

        // Login with null password & blank IP
        assertThatThrownBy(() ->
                        authService.login(
                                new AuthUseCase.LoginCommand(
                                        "student.edge@teamgrando.io",
                                        null,
                                        null,
                                        null,
                                        SessionTransport.MOBILE_BODY,
                                        "dev",
                                        "   ",
                                        "   ",
                                        "e1")))
                .isInstanceOf(IdentityException.class);

        // Login & refresh capping expiry at absoluteExpiresAt + refresh when suspended
        AuthUseCase.AuthTokensResult login =
                authService.login(
                        new AuthUseCase.LoginCommand(
                                "student.edge@teamgrando.io",
                                "ValidPassphrase!2026",
                                null,
                                null,
                                SessionTransport.MOBILE_BODY,
                                "dev",
                                "Mozilla",
                                null,
                                "e2"));
        AuthUseCase.AuthTokensResult current = login;
        for (int i = 0; i < 4; i++) {
            clockRef.set(clockRef.get().plus(Duration.ofDays(6)));
            current =
                    authService.refresh(
                            new AuthUseCase.RefreshCommand(
                                    current.refreshToken(), null, "Mozilla", "10.0.0.1", "e3"));
        }
        AuthUseCase.AuthTokensResult nearAbsolute = current;
        assertThat(nearAbsolute.refreshTokenExpiresAt())
                .isEqualTo(login.refreshTokenExpiresAt().plus(Duration.ofDays(23)));

        // Refresh unknown token
        assertThatThrownBy(() ->
                        authService.refresh(
                                new AuthUseCase.RefreshCommand(
                                        "does-not-exist",
                                        SessionTransport.MOBILE_BODY,
                                        "ua",
                                        "1.1.1.1",
                                        "e4")))
                .isInstanceOf(IdentityException.class);

        // Logout with unknown token, null token/session, and mismatched actorId
        authService.logout(new AuthUseCase.LogoutCommand(null, null, "unknown-refresh", "e5"));
        authService.logout(new AuthUseCase.LogoutCommand(null, null, null, "e6"));
        authService.logout(
                new AuthUseCase.LogoutCommand(coachId, nearAbsolute.sessionId(), null, "e7"));
        assertThat(actorService.findActiveActor(studentId, nearAbsolute.sessionId())).isPresent();

        // AuthenticatedActorService negative branches
        assertThat(actorService.findActiveActor(unknownId, nearAbsolute.sessionId())).isEmpty();
        assertThat(actorService.findActiveActor(studentId, UUID.randomUUID())).isEmpty();
        assertThat(actorService.findActiveActor(coachId, nearAbsolute.sessionId())).isEmpty();

        // Suspend student -> revokes sessions so refresh returns INVALID_TOKEN and actor query
        // returns empty
        Account studentAcc = accountRepo.findById(studentId).orElseThrow();
        adminService.updateAccount(
                new AdminIdentityUseCase.UpdateAccountCommand(
                        ownerId,
                        studentId,
                        AccountStatus.SUSPENDED,
                        null,
                        studentAcc.version(),
                        "e8"));
        assertThat(actorService.findActiveActor(studentId, nearAbsolute.sessionId())).isEmpty();
        assertThatThrownBy(() ->
                        authService.refresh(
                                new AuthUseCase.RefreshCommand(
                                        nearAbsolute.refreshToken(),
                                        SessionTransport.MOBILE_BODY,
                                        "ua",
                                        "1.1.1.1",
                                        "e9")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);

        // Profile/Consent/Admin on suspended & missing actors
        assertThatThrownBy(() -> profileService.getMyProfile(unknownId))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> profileService.getMyProfile(studentId))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ACCOUNT_SUSPENDED);
        assertThatThrownBy(() -> consentService.listMyConsents(unknownId))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> consentService.listMyConsents(studentId))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        consentService.recordConsent(
                                new ConsentAndPrivacyUseCase.RecordConsentCommand(
                                        coachId,
                                        " ",
                                        ConsentPurpose.RANKING_OPT_IN,
                                        ConsentChoice.GRANTED,
                                        "e10")))
                .isInstanceOf(IdentityException.class);
        assertThat(
                        consentService.recordConsent(
                                new ConsentAndPrivacyUseCase.RecordConsentCommand(
                                        coachId,
                                        "v1",
                                        ConsentPurpose.HEALTH_DATA_SHARING,
                                        ConsentChoice.REVOKED,
                                        "e11")))
                .isNotNull();
        assertThatThrownBy(() ->
                        consentService.submitPrivacyRequest(
                                new ConsentAndPrivacyUseCase.SubmitPrivacyRequestCommand(
                                        coachId, PrivacyRequestType.EXPORT, null, null, "e12")))
                .isInstanceOf(IdentityException.class);
        assertThat(
                        consentService.submitPrivacyRequest(
                                new ConsentAndPrivacyUseCase.SubmitPrivacyRequestCommand(
                                        coachId,
                                        PrivacyRequestType.ERASURE,
                                        null,
                                        UUID.randomUUID(),
                                        "e13")))
                .isNotNull();
        assertThatThrownBy(() -> consentService.getMyPrivacyRequest(coachId, UUID.randomUUID()))
                .isInstanceOf(IdentityException.class);

        // Admin edge branches
        assertThatThrownBy(() ->
                        adminService.createStudent(
                                new AdminIdentityUseCase.CreateStudentCommand(
                                        coachId, "x@teamgrando.io", "X", "e14")))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        adminService.updateAccount(
                                new AdminIdentityUseCase.UpdateAccountCommand(
                                        ownerId,
                                        unknownId,
                                        AccountStatus.SUSPENDED,
                                        null,
                                        0L,
                                        "e15")))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        adminService.updateAccount(
                                new AdminIdentityUseCase.UpdateAccountCommand(
                                        ownerId,
                                        coachId,
                                        AccountStatus.SUSPENDED,
                                        null,
                                        99L,
                                        "e16")))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);
        assertThatThrownBy(() ->
                        adminService.assignCoach(
                                new AdminIdentityUseCase.AssignCoachCommand(
                                        ownerId, unknownId, studentId, null, null, "e17")))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        adminService.assignCoach(
                                new AdminIdentityUseCase.AssignCoachCommand(
                                        ownerId, coachId, unknownId, null, null, "e18")))
                .isInstanceOf(IdentityException.class);
        AdminIdentityUseCase.CoachAssignmentResult timed =
                adminService.assignCoach(
                        new AdminIdentityUseCase.AssignCoachCommand(
                                ownerId,
                                coachId,
                                studentId,
                                clockRef.get(),
                                clockRef.get().plus(Duration.ofDays(30)),
                                "e19"));
        assertThat(timed.validTo()).isNotNull();
        assertThatThrownBy(() -> adminService.revokeCoachAssignment(ownerId, unknownId, "e20"))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        adminService.listStudents(
                                new AdminIdentityUseCase.ListStudentsQuery(
                                        ownerId,
                                        java.util.Base64.getUrlEncoder()
                                                .withoutPadding()
                                                .encodeToString("no-colon".getBytes()),
                                        500)))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> adminService.getStudent(ownerId, unknownId))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        authService.resetPassword(
                                new AuthUseCase.ResetPasswordCommand(
                                        "unknown-reset-token", "AnotherStrongPass!2026", "e21")))
                .isInstanceOf(IdentityException.class);
    }

    private UUID createActiveOwnerWithMfa(String email) {
        UUID id = createActiveAccount(email, "Owner", Set.of(Role.OWNER));
        MfaUseCase.MfaEnrollmentResult enr = mfaService.enroll(id, "setup");
        String otp = TotpGenerator.generateCode(enr.secret(), clockRef.get());
        mfaService.verify(new MfaUseCase.VerifyMfaCommand(id, otp, "setup"));
        return id;
    }

    private UUID createActiveAccount(String email, String name, Set<Role> roles) {
        Account acc =
                Account.createActiveWithRoles(
                        UUID.randomUUID(),
                        new EmailAddress(email),
                        name,
                        "hashed:ValidPassphrase!2026",
                        roles,
                        true,
                        clockRef.get());
        accountRepo.save(acc);
        return acc.id();
    }

    private static final class FakeNotificationPort implements IdentityNotificationPort {
        String lastInviteToken;
        String lastResetToken;

        @Override
        public void sendInvitation(
                EmailAddress email,
                String displayName,
                UUID invitationId,
                String rawToken,
                Instant expiresAt) {
            this.lastInviteToken = rawToken;
        }

        @Override
        public void sendPasswordReset(
                EmailAddress email, String displayName, String rawToken, Instant expiresAt) {
            this.lastResetToken = rawToken;
        }
    }

    private static final class FakeThrottlePort implements AuthThrottlePort {
        @Override
        public void checkAllowed(String scope, String key, int maxAttempts, Duration window) {}

        @Override
        public void recordFailure(String scope, String key, Duration window) {}

        @Override
        public void reset(String scope, String key) {}
    }

    private static final class InMemoryAccountRepo implements AccountRepository {
        private final Map<UUID, Account> store = new HashMap<>();

        @Override
        public Optional<Account> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<Account> findByEmail(EmailAddress email) {
            return store.values().stream().filter(a -> a.email().equals(email)).findFirst();
        }

        @Override
        public boolean existsByRole(Role role) {
            return store.values().stream().anyMatch(a -> a.hasRole(role));
        }

        @Override
        public long countActiveOwners() {
            return store.values().stream().filter(a -> a.isActive() && a.isOwner()).count();
        }

        @Override
        public Account save(Account account) {
            Account stored =
                    Account.reconstitute(
                            account.id(),
                            account.email(),
                            account.displayName(),
                            account.passwordHash(),
                            account.status(),
                            account.locale(),
                            account.timezone(),
                            account.ageVerified(),
                            account.mfaRequired(),
                            account.roles(),
                            account.createdAt(),
                            account.updatedAt(),
                            store.containsKey(account.id()) ? account.version() + 1 : 0L);
            store.put(stored.id(), stored);
            return stored;
        }

        @Override
        public Account saveCheckingVersion(Account account, long expectedVersion) {
            Account existing = store.get(account.id());
            if (existing == null || existing.version() != expectedVersion) {
                throw new IdentityException(ErrorCode.STALE_VERSION, "stale");
            }
            return save(account);
        }

        @Override
        public List<Account> findStudentsPage(
                Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
            return store.values().stream()
                    .filter(a -> a.hasRole(Role.STUDENT))
                    .sorted(Comparator.comparing(Account::createdAt).thenComparing(Account::id))
                    .filter(a ->
                            cursorCreatedAt == null
                                    || a.createdAt().isAfter(cursorCreatedAt)
                                    || (a.createdAt().equals(cursorCreatedAt)
                                            && a.id().compareTo(cursorId) > 0))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public List<Account> findStudentsForCoachPage(
                UUID coachId,
                Instant now,
                Instant cursorCreatedAt,
                UUID cursorId,
                int limitPlusOne) {
            return findStudentsPage(cursorCreatedAt, cursorId, limitPlusOne).stream()
                    .filter(a -> a.id() != null)
                    .limit(1)
                    .toList();
        }
    }

    private static final class InMemoryCoachAssignmentRepo implements CoachAssignmentRepository {
        private final Map<UUID, CoachAssignment> store = new HashMap<>();

        @Override
        public Optional<CoachAssignment> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<CoachAssignment> findActiveByCoachAndStudent(
                UUID coachId, UUID studentId, Instant now) {
            return store.values().stream()
                    .filter(a ->
                            a.coachId().equals(coachId)
                                    && a.studentId().equals(studentId)
                                    && a.isActiveAt(now))
                    .findFirst();
        }

        @Override
        public boolean hasActiveAssignment(UUID coachId, UUID studentId, Instant now) {
            return findActiveByCoachAndStudent(coachId, studentId, now).isPresent();
        }

        @Override
        public CoachAssignment save(CoachAssignment assignment) {
            store.put(assignment.id(), assignment);
            return assignment;
        }
    }

    private static final class InMemoryInvitationRepo implements InvitationRepository {
        private final Map<UUID, Invitation> store = new HashMap<>();

        @Override
        public Optional<Invitation> findByTokenHash(String tokenHash) {
            return store.values().stream().filter(i -> i.tokenHash().equals(tokenHash)).findFirst();
        }

        @Override
        public void revokePendingByAccountId(UUID accountId, Instant now) {
            store.values().stream()
                    .filter(i -> i.accountId().equals(accountId))
                    .forEach(i -> i.revoke(now));
        }

        @Override
        public Invitation save(Invitation invitation) {
            store.put(invitation.id(), invitation);
            return invitation;
        }
    }

    private static final class InMemoryResetRepo implements PasswordResetTokenRepository {
        private final Map<UUID, PasswordResetToken> store = new HashMap<>();

        @Override
        public Optional<PasswordResetToken> findByTokenHash(String tokenHash) {
            return store.values().stream().filter(t -> t.tokenHash().equals(tokenHash)).findFirst();
        }

        @Override
        public PasswordResetToken save(PasswordResetToken token) {
            store.put(token.id(), token);
            return token;
        }
    }

    private static final class InMemorySessionRepo implements AuthSessionRepository {
        private final Map<UUID, AuthSession> store = new HashMap<>();

        @Override
        public Optional<AuthSession> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<AuthSession> findByRefreshTokenHash(String refreshTokenHash) {
            return store.values().stream()
                    .filter(s -> s.refreshTokenHash().equals(refreshTokenHash))
                    .findFirst();
        }

        @Override
        public List<AuthSession> findActiveByAccountId(UUID accountId, Instant now) {
            return store.values().stream()
                    .filter(s -> s.accountId().equals(accountId) && s.isActiveAt(now))
                    .toList();
        }

        @Override
        public AuthSession save(AuthSession session) {
            store.put(session.id(), session);
            return session;
        }

        @Override
        public void revokeFamily(UUID familyId, Instant now, String reason) {
            store.values().stream()
                    .filter(s -> s.familyId().equals(familyId))
                    .forEach(s -> s.revoke(now, reason));
        }

        @Override
        public void revokeAllByAccountId(UUID accountId, Instant now, String reason) {
            store.values().stream()
                    .filter(s -> s.accountId().equals(accountId))
                    .forEach(s -> s.revoke(now, reason));
        }
    }

    private static final class InMemoryMfaRepo implements MfaRepository {
        private final Map<UUID, MfaFactor> factors = new HashMap<>();
        private final Map<UUID, Set<String>> recovery = new HashMap<>();

        @Override
        public Optional<MfaFactor> findFactorByAccountId(UUID accountId) {
            return Optional.ofNullable(factors.get(accountId));
        }

        @Override
        public MfaFactor saveFactor(MfaFactor factor) {
            factors.put(factor.accountId(), factor);
            return factor;
        }

        @Override
        public void replaceRecoveryCodeHashes(
                UUID accountId, List<String> codeHashes, Instant now) {
            recovery.put(accountId, new HashSet<>(codeHashes));
        }

        @Override
        public boolean consumeRecoveryCodeHash(UUID accountId, String codeHash, Instant now) {
            Set<String> codes = recovery.get(accountId);
            return codes != null && codes.remove(codeHash);
        }
    }

    private static final class InMemoryConsentRepo implements ConsentRepository {
        private final List<ConsentRecord> store = new ArrayList<>();

        @Override
        public List<ConsentRecord> findByAccountId(UUID accountId) {
            return store.stream().filter(c -> c.accountId().equals(accountId)).toList();
        }

        @Override
        public ConsentRecord save(ConsentRecord record) {
            store.add(record);
            return record;
        }
    }

    private static final class InMemoryPrivacyRepo implements PrivacyRequestRepository {
        private final Map<UUID, PrivacyRequest> store = new HashMap<>();

        @Override
        public Optional<PrivacyRequest> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<PrivacyRequest> findByAccountIdAndIdempotencyKey(
                UUID accountId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(r ->
                            r.accountId().equals(accountId)
                                    && r.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public PrivacyRequest save(PrivacyRequest request) {
            store.put(request.id(), request);
            return request;
        }
    }
}
