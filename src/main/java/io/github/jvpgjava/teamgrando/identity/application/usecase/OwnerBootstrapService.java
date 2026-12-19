package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.port.in.OwnerBootstrapUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.service.PasswordPolicy;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class OwnerBootstrapService implements OwnerBootstrapUseCase {

    private final AccountRepository accountRepository;
    private final IdentityAuditRepository auditRepository;
    private final PasswordHasherPort passwordHasher;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public OwnerBootstrapService(
            AccountRepository accountRepository,
            IdentityAuditRepository auditRepository,
            PasswordHasherPort passwordHasher,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.accountRepository = accountRepository;
        this.auditRepository = auditRepository;
        this.passwordHasher = passwordHasher;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public boolean bootstrapOwner(BootstrapOwnerCommand command) {
        return transactionPort.executeInTransaction(() -> {
            if (accountRepository.existsByRole(Role.OWNER)) {
                return false;
            }
            EmailAddress email = new EmailAddress(command.email());
            PasswordPolicy.validate(command.rawPassword(), email);
            Instant now = timeProvider.now();

            Account owner =
                    Account.createActiveWithRoles(
                            UUID.randomUUID(),
                            email,
                            command.displayName(),
                            passwordHasher.hash(command.rawPassword()),
                            Set.of(Role.OWNER),
                            true,
                            now);
            Account saved = accountRepository.save(owner);
            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            saved.id(),
                            "OWNER_BOOTSTRAPPED",
                            "ACCOUNT",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "initial_owner",
                            "bootstrap",
                            now));
            return true;
        });
    }
}
