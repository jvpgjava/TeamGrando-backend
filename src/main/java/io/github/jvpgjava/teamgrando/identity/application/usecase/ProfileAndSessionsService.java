package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ProfileAndSessionsUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class ProfileAndSessionsService implements ProfileAndSessionsUseCase {

    private final AccountRepository accountRepository;
    private final AuthSessionRepository sessionRepository;
    private final MfaRepository mfaRepository;
    private final IdentityAuditRepository auditRepository;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final IdentityPolicySettings settings;

    public ProfileAndSessionsService(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            MfaRepository mfaRepository,
            IdentityAuditRepository auditRepository,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        this.accountRepository = accountRepository;
        this.sessionRepository = sessionRepository;
        this.mfaRepository = mfaRepository;
        this.auditRepository = auditRepository;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
    }

    @Override
    public AccountProfileResult getMyProfile(UUID actorId) {
        Account account = loadActiveAccount(actorId);
        return toProfileResult(account);
    }

    @Override
    public AccountProfileResult updateMyProfile(UpdateMyProfileCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            Account account = loadActiveAccount(command.actorId());
            if (account.version() != command.expectedVersion()) {
                throw new IdentityException(
                        ErrorCode.STALE_VERSION,
                        "Versão desatualizada; recarregue o perfil antes de editar.");
            }
            account.updateProfile(command.displayName(), command.locale(), command.timezone(), now);
            Account saved =
                    accountRepository.saveCheckingVersion(account, command.expectedVersion());
            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            saved.id(),
                            "PROFILE_UPDATED",
                            "ACCOUNT",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "self_update",
                            command.traceId(),
                            now));
            return toProfileResult(saved);
        });
    }

    @Override
    public PermissionsResult getMyPermissions(UUID actorId) {
        Account account = loadActiveAccount(actorId);
        Set<String> capabilities = new LinkedHashSet<>();
        capabilities.add("profile:read");
        capabilities.add("profile:update");
        capabilities.add("sessions:manage");
        capabilities.add("consents:manage");
        capabilities.add("privacy:request");

        boolean mfaEnabled =
                mfaRepository
                        .findFactorByAccountId(account.id())
                        .map(MfaFactor::isActive)
                        .orElse(false);

        if (account.hasRole(Role.OWNER)) {
            if (mfaEnabled) {
                capabilities.add("admin:students:read");
                capabilities.add("admin:students:write");
                capabilities.add("admin:accounts:manage");
                capabilities.add("admin:coach-assignments:manage");
            } else {
                capabilities.add("auth:mfa:enroll-required");
            }
        }
        if (account.hasRole(Role.COACH)) {
            capabilities.add("coach:assigned-students:read");
        }
        if (account.hasRole(Role.STUDENT)) {
            capabilities.add("student:self:read");
        }

        return new PermissionsResult(
                account.id(),
                account.roles(),
                Set.copyOf(capabilities),
                settings.healthDataEnabled(),
                settings.pilotAdultOnly());
    }

    @Override
    public List<SessionView> listMySessions(UUID actorId, UUID currentSessionId) {
        loadActiveAccount(actorId);
        Instant now = timeProvider.now();
        return sessionRepository.findActiveByAccountId(actorId, now).stream()
                .map(session ->
                        new SessionView(
                                session.id(),
                                session.transport(),
                                session.deviceLabel(),
                                session.userAgentMasked(),
                                session.ipMasked(),
                                session.createdAt(),
                                session.lastUsedAt(),
                                session.expiresAt(),
                                session.id().equals(currentSessionId)))
                .toList();
    }

    @Override
    public void revokeMySession(UUID actorId, UUID sessionId, String traceId) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            loadActiveAccount(actorId);
            AuthSession session =
                    sessionRepository
                            .findById(sessionId)
                            .filter(found -> found.accountId().equals(actorId))
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Sessão não encontrada."));
            session.revoke(now, "REVOKED_BY_OWNER");
            sessionRepository.save(session);
            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            actorId,
                            "SESSION_REVOKED",
                            "SESSION",
                            sessionId.toString(),
                            AuditOutcome.SUCCESS,
                            "self_revoke",
                            traceId,
                            now));
        });
    }

    private Account loadActiveAccount(UUID actorId) {
        Account account =
                accountRepository
                        .findById(actorId)
                        .orElseThrow(() ->
                                new IdentityException(
                                        ErrorCode.UNAUTHORIZED, "Conta não encontrada."));
        if (!account.isActive()) {
            throw new IdentityException(ErrorCode.ACCOUNT_SUSPENDED, "Conta suspensa ou inativa.");
        }
        return account;
    }

    private AccountProfileResult toProfileResult(Account account) {
        boolean mfaEnabled =
                mfaRepository
                        .findFactorByAccountId(account.id())
                        .map(MfaFactor::isActive)
                        .orElse(false);
        return new AccountProfileResult(
                account.id(),
                account.email().value(),
                account.displayName(),
                account.status(),
                account.locale(),
                account.timezone(),
                account.ageVerified(),
                account.mfaRequired(),
                mfaEnabled,
                account.roles(),
                account.version());
    }
}
