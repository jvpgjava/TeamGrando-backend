package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthenticatedActorQuery;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class AuthenticatedActorService implements AuthenticatedActorQuery {

    private final AccountRepository accountRepository;
    private final AuthSessionRepository sessionRepository;
    private final MfaRepository mfaRepository;
    private final TimeProvider timeProvider;

    public AuthenticatedActorService(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            MfaRepository mfaRepository,
            TimeProvider timeProvider) {
        this.accountRepository = accountRepository;
        this.sessionRepository = sessionRepository;
        this.mfaRepository = mfaRepository;
        this.timeProvider = timeProvider;
    }

    @Override
    public Optional<AuthenticatedActor> findActiveActor(UUID accountId, UUID sessionId) {
        Instant now = timeProvider.now();
        Optional<Account> maybeAccount = accountRepository.findById(accountId);
        if (maybeAccount.isEmpty() || !maybeAccount.get().isActive()) {
            return Optional.empty();
        }
        Optional<AuthSession> maybeSession = sessionRepository.findById(sessionId);
        if (maybeSession.isEmpty()
                || !maybeSession.get().accountId().equals(accountId)
                || !maybeSession.get().isActiveAt(now)) {
            return Optional.empty();
        }
        Account account = maybeAccount.get();
        boolean hasActiveMfa =
                mfaRepository
                        .findFactorByAccountId(accountId)
                        .map(MfaFactor::isActive)
                        .orElse(false);
        boolean mfaEnrollmentRequired = account.mfaRequired() && !hasActiveMfa;
        return Optional.of(
                new AuthenticatedActor(
                        account.id(), sessionId, account.roles(), mfaEnrollmentRequired));
    }
}
