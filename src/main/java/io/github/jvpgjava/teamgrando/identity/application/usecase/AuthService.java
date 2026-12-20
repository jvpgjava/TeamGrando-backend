package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccessTokenPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthThrottlePort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.InvitationRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordResetTokenRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.Invitation;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.PasswordResetToken;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import io.github.jvpgjava.teamgrando.identity.domain.service.PasswordPolicy;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

public final class AuthService implements AuthUseCase {

    private static final String LOGIN_SCOPE = "auth.login";
    private static final String RESET_SCOPE = "auth.reset";
    private static final String GENERIC_LOGIN_ERROR = "Credenciais inválidas.";

    private final AccountRepository accountRepository;
    private final AuthSessionRepository sessionRepository;
    private final InvitationRepository invitationRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final MfaRepository mfaRepository;
    private final ConsentRepository consentRepository;
    private final IdentityAuditRepository auditRepository;
    private final PasswordHasherPort passwordHasher;
    private final TokenCryptoPort tokenCrypto;
    private final AccessTokenPort accessTokenPort;
    private final AuthThrottlePort throttlePort;
    private final IdentityNotificationPort notificationPort;
    private final OutboxPublisherPort outboxPublisher;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final IdentityPolicySettings settings;

    public AuthService(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            InvitationRepository invitationRepository,
            PasswordResetTokenRepository resetTokenRepository,
            MfaRepository mfaRepository,
            ConsentRepository consentRepository,
            IdentityAuditRepository auditRepository,
            PasswordHasherPort passwordHasher,
            TokenCryptoPort tokenCrypto,
            AccessTokenPort accessTokenPort,
            AuthThrottlePort throttlePort,
            IdentityNotificationPort notificationPort,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        this(
                accountRepository,
                sessionRepository,
                invitationRepository,
                resetTokenRepository,
                mfaRepository,
                consentRepository,
                auditRepository,
                passwordHasher,
                tokenCrypto,
                accessTokenPort,
                throttlePort,
                notificationPort,
                event -> {},
                transactionPort,
                timeProvider,
                settings);
    }

    public AuthService(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            InvitationRepository invitationRepository,
            PasswordResetTokenRepository resetTokenRepository,
            MfaRepository mfaRepository,
            ConsentRepository consentRepository,
            IdentityAuditRepository auditRepository,
            PasswordHasherPort passwordHasher,
            TokenCryptoPort tokenCrypto,
            AccessTokenPort accessTokenPort,
            AuthThrottlePort throttlePort,
            IdentityNotificationPort notificationPort,
            OutboxPublisherPort outboxPublisher,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        this.accountRepository = accountRepository;
        this.sessionRepository = sessionRepository;
        this.invitationRepository = invitationRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.mfaRepository = mfaRepository;
        this.consentRepository = consentRepository;
        this.auditRepository = auditRepository;
        this.passwordHasher = passwordHasher;
        this.tokenCrypto = tokenCrypto;
        this.accessTokenPort = accessTokenPort;
        this.throttlePort = throttlePort;
        this.notificationPort = notificationPort;
        this.outboxPublisher = outboxPublisher;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
    }

    @Override
    public AuthTokensResult login(LoginCommand command) {
        EmailAddress email = new EmailAddress(command.email());
        String throttleKey = buildThrottleKey(command.clientIp(), email.value());
        throttlePort.checkAllowed(
                LOGIN_SCOPE, throttleKey, settings.loginMaxAttempts(), settings.loginWindow());

        Instant now = timeProvider.now();
        Optional<Account> maybeAccount = accountRepository.findByEmail(email);
        if (maybeAccount.isEmpty()) {
            throttlePort.recordFailure(LOGIN_SCOPE, throttleKey, settings.loginWindow());
            recordAudit(
                    null,
                    "AUTH_LOGIN",
                    "ACCOUNT",
                    null,
                    AuditOutcome.FAILURE,
                    "unknown",
                    command.traceId(),
                    now);
            throw new IdentityException(ErrorCode.INVALID_CREDENTIALS, GENERIC_LOGIN_ERROR);
        }

        Account account = maybeAccount.get();
        if (account.isSuspended() || !account.isActive() || account.passwordHash() == null) {
            throttlePort.recordFailure(LOGIN_SCOPE, throttleKey, settings.loginWindow());
            recordAudit(
                    account.id(),
                    "AUTH_LOGIN",
                    "ACCOUNT",
                    account.id().toString(),
                    AuditOutcome.DENIED,
                    "account_not_active",
                    command.traceId(),
                    now);
            throw new IdentityException(ErrorCode.INVALID_CREDENTIALS, GENERIC_LOGIN_ERROR);
        }

        if (command.password() == null
                || !passwordHasher.matches(command.password(), account.passwordHash())) {
            throttlePort.recordFailure(LOGIN_SCOPE, throttleKey, settings.loginWindow());
            recordAudit(
                    account.id(),
                    "AUTH_LOGIN",
                    "ACCOUNT",
                    account.id().toString(),
                    AuditOutcome.FAILURE,
                    "bad_password",
                    command.traceId(),
                    now);
            throw new IdentityException(ErrorCode.INVALID_CREDENTIALS, GENERIC_LOGIN_ERROR);
        }

        Optional<MfaFactor> maybeFactor = mfaRepository.findFactorByAccountId(account.id());
        boolean hasActiveMfa = maybeFactor.map(MfaFactor::isActive).orElse(false);
        boolean mfaEnrollmentRequired = account.mfaRequired() && !hasActiveMfa;

        if (hasActiveMfa) {
            verifySecondFactor(account, maybeFactor.get(), command, throttleKey, now);
        }

        throttlePort.reset(LOGIN_SCOPE, throttleKey);
        return transactionPort.executeInTransaction(() -> {
            SessionTransport transport =
                    command.transport() != null ? command.transport() : SessionTransport.WEB_COOKIE;
            String rawRefresh = tokenCrypto.generateOpaqueToken();
            UUID sessionId = UUID.randomUUID();
            UUID familyId = UUID.randomUUID();
            Instant refreshExpiresAt = now.plus(settings.refreshInactivityTtl());
            Instant absoluteExpiresAt = now.plus(settings.refreshAbsoluteTtl());

            AuthSession session =
                    new AuthSession(
                            sessionId,
                            account.id(),
                            familyId,
                            tokenCrypto.sha256Hex(rawRefresh),
                            transport,
                            command.deviceLabel(),
                            ClientMetadataMasker.maskUserAgent(command.userAgent()),
                            ClientMetadataMasker.maskIp(command.clientIp()),
                            now,
                            now,
                            refreshExpiresAt,
                            absoluteExpiresAt,
                            null,
                            null,
                            null);
            sessionRepository.save(session);

            AccessTokenPort.IssuedAccessToken access =
                    accessTokenPort.issue(account, sessionId, now);
            recordAudit(
                    account.id(),
                    "AUTH_LOGIN",
                    "SESSION",
                    sessionId.toString(),
                    AuditOutcome.SUCCESS,
                    transport.name(),
                    command.traceId(),
                    now);

            return new AuthTokensResult(
                    account.id(),
                    sessionId,
                    access.token(),
                    access.expiresAt(),
                    rawRefresh,
                    refreshExpiresAt,
                    account.roles(),
                    mfaEnrollmentRequired);
        });
    }

    @Override
    public AuthTokensResult refresh(RefreshCommand command) {
        if (command.refreshToken() == null || command.refreshToken().isBlank()) {
            throw new IdentityException(ErrorCode.INVALID_TOKEN, "Token de atualização ausente.");
        }
        Instant now = timeProvider.now();
        String tokenHash = tokenCrypto.sha256Hex(command.refreshToken());

        RefreshOutcome outcome =
                transactionPort.executeInTransaction(() -> {
                    AuthSession existing =
                            sessionRepository
                                    .findByRefreshTokenHash(tokenHash)
                                    .orElseThrow(() ->
                                            new IdentityException(
                                                    ErrorCode.INVALID_TOKEN,
                                                    "Sessão inválida ou expirada."));

                    if (existing.isRotated()) {
                        sessionRepository.revokeFamily(
                                existing.familyId(), now, "REFRESH_REPLAY_DETECTED");
                        recordAudit(
                                existing.accountId(),
                                "AUTH_REFRESH_REPLAY",
                                "SESSION_FAMILY",
                                existing.familyId().toString(),
                                AuditOutcome.DENIED,
                                "family_revoked",
                                command.traceId(),
                                now);
                        return RefreshOutcome.rejected(
                                ErrorCode.INVALID_TOKEN,
                                "Reutilização de sessão detectada; família de sessões"
                                        + " revogada.");
                    }

                    if (!existing.isActiveAt(now)) {
                        throw new IdentityException(
                                ErrorCode.INVALID_TOKEN, "Sessão expirada ou revogada.");
                    }

                    if (command.expectedTransport() != null
                            && existing.transport() != command.expectedTransport()) {
                        throw new IdentityException(
                                ErrorCode.INVALID_TOKEN, "Transporte incompatível com a sessão.");
                    }

                    Account account =
                            accountRepository
                                    .findById(existing.accountId())
                                    .orElseThrow(() ->
                                            new IdentityException(
                                                    ErrorCode.INVALID_TOKEN,
                                                    "Conta não encontrada."));
                    if (!account.isActive()) {
                        sessionRepository.revokeAllByAccountId(
                                account.id(), now, "ACCOUNT_INACTIVE");
                        return RefreshOutcome.rejected(
                                ErrorCode.ACCOUNT_SUSPENDED, "Conta suspensa ou inativa.");
                    }

                    existing.markRotated(now);
                    sessionRepository.save(existing);

                    String newRawRefresh = tokenCrypto.generateOpaqueToken();
                    UUID newSessionId = UUID.randomUUID();
                    Instant candidateExpiry = now.plus(settings.refreshInactivityTtl());
                    Instant effectiveExpiry =
                            candidateExpiry.isBefore(existing.absoluteExpiresAt())
                                    ? candidateExpiry
                                    : existing.absoluteExpiresAt();

                    AuthSession rotatedSession =
                            new AuthSession(
                                    newSessionId,
                                    account.id(),
                                    existing.familyId(),
                                    tokenCrypto.sha256Hex(newRawRefresh),
                                    existing.transport(),
                                    existing.deviceLabel(),
                                    ClientMetadataMasker.maskUserAgent(command.userAgent()),
                                    ClientMetadataMasker.maskIp(command.clientIp()),
                                    now,
                                    now,
                                    effectiveExpiry,
                                    existing.absoluteExpiresAt(),
                                    null,
                                    null,
                                    null);
                    sessionRepository.save(rotatedSession);

                    boolean hasActiveMfa =
                            mfaRepository
                                    .findFactorByAccountId(account.id())
                                    .map(MfaFactor::isActive)
                                    .orElse(false);
                    boolean mfaEnrollmentRequired = account.mfaRequired() && !hasActiveMfa;

                    AccessTokenPort.IssuedAccessToken access =
                            accessTokenPort.issue(account, newSessionId, now);
                    recordAudit(
                            account.id(),
                            "AUTH_REFRESH",
                            "SESSION",
                            newSessionId.toString(),
                            AuditOutcome.SUCCESS,
                            "rotated",
                            command.traceId(),
                            now);

                    return RefreshOutcome.succeeded(
                            new AuthTokensResult(
                                    account.id(),
                                    newSessionId,
                                    access.token(),
                                    access.expiresAt(),
                                    newRawRefresh,
                                    effectiveExpiry,
                                    account.roles(),
                                    mfaEnrollmentRequired));
                });

        if (outcome.errorCode() != null) {
            throw new IdentityException(outcome.errorCode(), outcome.errorDetail());
        }
        return outcome.tokens();
    }

    private record RefreshOutcome(
            AuthTokensResult tokens, ErrorCode errorCode, String errorDetail) {
        static RefreshOutcome succeeded(AuthTokensResult tokens) {
            return new RefreshOutcome(tokens, null, null);
        }

        static RefreshOutcome rejected(ErrorCode errorCode, String errorDetail) {
            return new RefreshOutcome(null, errorCode, errorDetail);
        }
    }

    @Override
    public void logout(LogoutCommand command) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            Optional<AuthSession> session = Optional.empty();
            if (command.refreshToken() != null && !command.refreshToken().isBlank()) {
                session =
                        sessionRepository.findByRefreshTokenHash(
                                tokenCrypto.sha256Hex(command.refreshToken()));
            } else if (command.sessionId() != null) {
                session = sessionRepository.findById(command.sessionId());
            }

            if (session.isPresent()) {
                AuthSession found = session.get();
                if (command.actorId() == null || found.accountId().equals(command.actorId())) {
                    found.revoke(now, "USER_LOGOUT");
                    sessionRepository.save(found);
                    recordAudit(
                            found.accountId(),
                            "AUTH_LOGOUT",
                            "SESSION",
                            found.id().toString(),
                            AuditOutcome.SUCCESS,
                            "revoked",
                            command.traceId(),
                            now);
                }
            }
        });
    }

    @Override
    public AcceptInvitationResult acceptInvitation(AcceptInvitationCommand command) {
        if (command.token() == null || command.token().isBlank()) {
            throw new IdentityException(ErrorCode.INVALID_TOKEN, "Token de convite obrigatório.");
        }
        if (!settings.termsPolicyVersion().equals(command.termsPolicyVersion())
                || !settings.privacyPolicyVersion().equals(command.privacyPolicyVersion())) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Versões vigentes dos termos de uso e política de privacidade são"
                            + " obrigatórias.");
        }

        Instant now = timeProvider.now();
        String tokenHash = tokenCrypto.sha256Hex(command.token());

        return transactionPort.executeInTransaction(() -> {
            Invitation invitation =
                    invitationRepository
                            .findByTokenHash(tokenHash)
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.INVALID_TOKEN,
                                            "Convite inválido, expirado ou já utilizado."));

            invitation.consume(now);

            Account account =
                    accountRepository
                            .findById(invitation.accountId())
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.INVALID_TOKEN,
                                            "Conta associada ao convite não encontrada."));

            PasswordPolicy.validate(command.password(), account.email());
            if (command.displayName() != null && !command.displayName().isBlank()) {
                account.updateProfile(command.displayName(), null, null, now);
            }
            String passwordHash = passwordHasher.hash(command.password());
            account.activate(
                    passwordHash, command.age18Confirmed(), settings.pilotAdultOnly(), now);

            invitationRepository.save(invitation);
            Account saved = accountRepository.save(account);

            consentRepository.save(
                    new ConsentRecord(
                            UUID.randomUUID(),
                            saved.id(),
                            command.termsPolicyVersion(),
                            ConsentPurpose.TERMS_OF_SERVICE,
                            ConsentChoice.GRANTED,
                            now));
            consentRepository.save(
                    new ConsentRecord(
                            UUID.randomUUID(),
                            saved.id(),
                            command.privacyPolicyVersion(),
                            ConsentPurpose.PRIVACY_POLICY,
                            ConsentChoice.GRANTED,
                            now));
            if (command.age18Confirmed()) {
                consentRepository.save(
                        new ConsentRecord(
                                UUID.randomUUID(),
                                saved.id(),
                                command.termsPolicyVersion(),
                                ConsentPurpose.AGE_18_CONFIRMATION,
                                ConsentChoice.GRANTED,
                                now));
            }

            recordAudit(
                    saved.id(),
                    "INVITATION_ACCEPTED",
                    "ACCOUNT",
                    saved.id().toString(),
                    AuditOutcome.SUCCESS,
                    "activated",
                    command.traceId(),
                    now);
            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "AccountActivated.v1",
                            1,
                            saved.id(),
                            now,
                            command.traceId(),
                            Map.of("accountId", saved.id().toString())));

            return new AcceptInvitationResult(
                    saved.id(), saved.email().value(), saved.displayName());
        });
    }

    @Override
    public void requestPasswordReset(PasswordResetRequestCommand command) {
        EmailAddress email = new EmailAddress(command.email());
        String throttleKey = buildThrottleKey(command.clientIp(), email.value());
        throttlePort.checkAllowed(
                RESET_SCOPE, throttleKey, settings.resetMaxAttempts(), settings.resetWindow());
        throttlePort.recordFailure(RESET_SCOPE, throttleKey, settings.resetWindow());

        Instant now = timeProvider.now();
        Optional<Account> maybeAccount = accountRepository.findByEmail(email);
        if (maybeAccount.isEmpty() || !maybeAccount.get().isActive()) {
            recordAudit(
                    null,
                    "PASSWORD_RESET_REQUESTED",
                    "ACCOUNT",
                    null,
                    AuditOutcome.SUCCESS,
                    "generic_accepted",
                    command.traceId(),
                    now);
            return;
        }

        Account account = maybeAccount.get();
        String rawToken = tokenCrypto.generateOpaqueToken();
        Instant expiresAt = now.plus(settings.passwordResetTtl());

        transactionPort.runInTransaction(() -> {
            PasswordResetToken token =
                    new PasswordResetToken(
                            UUID.randomUUID(),
                            account.id(),
                            tokenCrypto.sha256Hex(rawToken),
                            expiresAt,
                            null,
                            now);
            resetTokenRepository.save(token);
            recordAudit(
                    account.id(),
                    "PASSWORD_RESET_REQUESTED",
                    "ACCOUNT",
                    account.id().toString(),
                    AuditOutcome.SUCCESS,
                    "token_issued",
                    command.traceId(),
                    now);
        });

        notificationPort.sendPasswordReset(
                account.email(), account.displayName(), rawToken, expiresAt);
    }

    @Override
    public void resetPassword(ResetPasswordCommand command) {
        if (command.token() == null || command.token().isBlank()) {
            throw new IdentityException(
                    ErrorCode.INVALID_TOKEN, "Token de redefinição obrigatório.");
        }
        Instant now = timeProvider.now();
        String tokenHash = tokenCrypto.sha256Hex(command.token());

        transactionPort.runInTransaction(() -> {
            PasswordResetToken resetToken =
                    resetTokenRepository
                            .findByTokenHash(tokenHash)
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.INVALID_TOKEN,
                                            "Token de redefinição inválido, expirado ou já"
                                                    + " utilizado."));

            resetToken.consume(now);

            Account account =
                    accountRepository
                            .findById(resetToken.accountId())
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.INVALID_TOKEN, "Conta não encontrada."));

            PasswordPolicy.validate(command.newPassword(), account.email());
            account.changePassword(passwordHasher.hash(command.newPassword()), now);

            resetTokenRepository.save(resetToken);
            accountRepository.save(account);
            sessionRepository.revokeAllByAccountId(account.id(), now, "PASSWORD_RESET");

            recordAudit(
                    account.id(),
                    "PASSWORD_RESET_COMPLETED",
                    "ACCOUNT",
                    account.id().toString(),
                    AuditOutcome.SUCCESS,
                    "sessions_revoked",
                    command.traceId(),
                    now);
        });
    }

    private void verifySecondFactor(
            Account account,
            MfaFactor factor,
            LoginCommand command,
            String throttleKey,
            Instant now) {
        boolean hasOtp = command.otpCode() != null && !command.otpCode().isBlank();
        boolean hasRecovery = command.recoveryCode() != null && !command.recoveryCode().isBlank();

        if (!hasOtp && !hasRecovery) {
            recordAudit(
                    account.id(),
                    "AUTH_LOGIN_MFA",
                    "ACCOUNT",
                    account.id().toString(),
                    AuditOutcome.DENIED,
                    "mfa_required",
                    command.traceId(),
                    now);
            throw new IdentityException(
                    ErrorCode.MFA_REQUIRED, "Código MFA obrigatório para concluir a autenticação.");
        }

        if (hasOtp) {
            String plainSecret = tokenCrypto.decryptSecret(factor.secretEncrypted());
            OptionalLong matchedStep =
                    TotpGenerator.verifyCode(plainSecret, command.otpCode().trim(), now, 1);
            if (matchedStep.isEmpty()) {
                throttlePort.recordFailure(LOGIN_SCOPE, throttleKey, settings.loginWindow());
                recordAudit(
                        account.id(),
                        "AUTH_LOGIN_MFA",
                        "ACCOUNT",
                        account.id().toString(),
                        AuditOutcome.FAILURE,
                        "invalid_otp",
                        command.traceId(),
                        now);
                throw new IdentityException(ErrorCode.INVALID_CREDENTIALS, "Código MFA inválido.");
            }
            factor.recordOtpStepUsed(matchedStep.getAsLong());
            mfaRepository.saveFactor(factor);
            return;
        }

        String normalizedRecovery = command.recoveryCode().trim().toUpperCase();
        boolean consumed =
                mfaRepository.consumeRecoveryCodeHash(
                        account.id(), tokenCrypto.sha256Hex(normalizedRecovery), now);
        if (!consumed) {
            throttlePort.recordFailure(LOGIN_SCOPE, throttleKey, settings.loginWindow());
            recordAudit(
                    account.id(),
                    "AUTH_LOGIN_MFA",
                    "ACCOUNT",
                    account.id().toString(),
                    AuditOutcome.FAILURE,
                    "invalid_recovery_code",
                    command.traceId(),
                    now);
            throw new IdentityException(
                    ErrorCode.INVALID_CREDENTIALS, "Código de recuperação inválido.");
        }
    }

    private static String buildThrottleKey(String clientIp, String email) {
        String ipPart = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        return ipPart + "|" + email;
    }

    private void recordAudit(
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            AuditOutcome outcome,
            String reason,
            String traceId,
            Instant now) {
        auditRepository.record(
                new IdentityAuditEntry(
                        UUID.randomUUID(),
                        actorId,
                        action,
                        targetType,
                        targetId,
                        outcome,
                        reason,
                        traceId,
                        now));
    }
}
