package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {

    Optional<Account> findById(UUID id);

    Optional<Account> findByEmail(EmailAddress email);

    boolean existsByRole(Role role);

    long countActiveOwners();

    Account save(Account account);

    Account saveCheckingVersion(Account account, long expectedVersion);

    List<Account> findStudentsPage(Instant cursorCreatedAt, UUID cursorId, int limitPlusOne);

    List<Account> findStudentsForCoachPage(
            UUID coachId, Instant now, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne);
}
