package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccountRepository implements AccountRepository {

    private final JdbcClient jdbc;

    public JdbcAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, email_normalized, display_name, password_hash, status,
                               locale, timezone, age_verified, mfa_required, created_at, updated_at, version
                        FROM identity_account
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapAccountRow)
                .optional();
    }

    @Override
    public Optional<Account> findByEmail(EmailAddress email) {
        return jdbc.sql(
                        """
                        SELECT id, email_normalized, display_name, password_hash, status,
                               locale, timezone, age_verified, mfa_required, created_at, updated_at, version
                        FROM identity_account
                        WHERE email_normalized = :email
                        """)
                .param("email", email.value())
                .query(this::mapAccountRow)
                .optional();
    }

    @Override
    public boolean existsByRole(Role role) {
        Integer count =
                jdbc.sql("SELECT COUNT(*) FROM identity_role_assignment WHERE role = :role")
                        .param("role", role.name())
                        .query(Integer.class)
                        .single();
        return count != null && count > 0;
    }

    @Override
    public long countActiveOwners() {
        Long count =
                jdbc.sql(
                                """
                                SELECT COUNT(DISTINCT a.id)
                                FROM identity_account a
                                JOIN identity_role_assignment r ON r.account_id = a.id
                                WHERE a.status = 'ACTIVE' AND r.role = 'OWNER'
                                """)
                        .query(Long.class)
                        .single();
        return count != null ? count : 0L;
    }

    @Override
    public Account save(Account account) {
        boolean exists =
                jdbc.sql("SELECT COUNT(*) FROM identity_account WHERE id = :id")
                                .param("id", account.id())
                                .query(Integer.class)
                                .single()
                        > 0;

        if (!exists) {
            jdbc.sql(
                            """
                            INSERT INTO identity_account (
                                id, email_normalized, display_name, password_hash, status,
                                locale, timezone, age_verified, mfa_required, created_at, updated_at, version
                            ) VALUES (
                                :id, :email, :displayName, :passwordHash, :status,
                                :locale, :timezone, :ageVerified, :mfaRequired, :createdAt, :updatedAt, :version
                            )
                            """)
                    .param("id", account.id())
                    .param("email", account.email().value())
                    .param("displayName", account.displayName())
                    .param("passwordHash", account.passwordHash())
                    .param("status", account.status().name())
                    .param("locale", account.locale())
                    .param("timezone", account.timezone())
                    .param("ageVerified", account.ageVerified())
                    .param("mfaRequired", account.mfaRequired())
                    .param("createdAt", toOffset(account.createdAt()))
                    .param("updatedAt", toOffset(account.updatedAt()))
                    .param("version", account.version())
                    .update();
            syncRoles(account.id(), account.roles(), account.updatedAt());
            return findById(account.id()).orElseThrow();
        }

        return saveCheckingVersion(account, account.version());
    }

    @Override
    public Account saveCheckingVersion(Account account, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_account
                                SET display_name = :displayName,
                                    password_hash = :passwordHash,
                                    status = :status,
                                    locale = :locale,
                                    timezone = :timezone,
                                    age_verified = :ageVerified,
                                    mfa_required = :mfaRequired,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("displayName", account.displayName())
                        .param("passwordHash", account.passwordHash())
                        .param("status", account.status().name())
                        .param("locale", account.locale())
                        .param("timezone", account.timezone())
                        .param("ageVerified", account.ageVerified())
                        .param("mfaRequired", account.mfaRequired())
                        .param("updatedAt", toOffset(account.updatedAt()))
                        .param("id", account.id())
                        .param("expectedVersion", expectedVersion)
                        .update();

        if (updated == 0) {
            throw new IdentityException(
                    ErrorCode.STALE_VERSION,
                    "Versão desatualizada; recarregue os dados antes de salvar.");
        }
        syncRoles(account.id(), account.roles(), account.updatedAt());
        return findById(account.id()).orElseThrow();
    }

    @Override
    public List<Account> findStudentsPage(
            Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
        if (cursorCreatedAt == null || cursorId == null) {
            return jdbc.sql(
                            """
                            SELECT a.id, a.email_normalized, a.display_name, a.password_hash, a.status,
                                   a.locale, a.timezone, a.age_verified, a.mfa_required, a.created_at, a.updated_at, a.version
                            FROM identity_account a
                            JOIN identity_role_assignment r ON r.account_id = a.id
                            WHERE r.role = 'STUDENT'
                            ORDER BY a.created_at ASC, a.id ASC
                            LIMIT :limit
                            """)
                    .param("limit", limitPlusOne)
                    .query(this::mapAccountRow)
                    .list();
        }
        return jdbc.sql(
                        """
                        SELECT a.id, a.email_normalized, a.display_name, a.password_hash, a.status,
                               a.locale, a.timezone, a.age_verified, a.mfa_required, a.created_at, a.updated_at, a.version
                        FROM identity_account a
                        JOIN identity_role_assignment r ON r.account_id = a.id
                        WHERE r.role = 'STUDENT'
                          AND (a.created_at > :cursorCreatedAt
                               OR (a.created_at = :cursorCreatedAt AND a.id > :cursorId))
                        ORDER BY a.created_at ASC, a.id ASC
                        LIMIT :limit
                        """)
                .param("cursorCreatedAt", toOffset(cursorCreatedAt))
                .param("cursorId", cursorId)
                .param("limit", limitPlusOne)
                .query(this::mapAccountRow)
                .list();
    }

    @Override
    public List<Account> findStudentsForCoachPage(
            UUID coachId, Instant now, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
        if (cursorCreatedAt == null || cursorId == null) {
            return jdbc.sql(
                            """
                            SELECT a.id, a.email_normalized, a.display_name, a.password_hash, a.status,
                                   a.locale, a.timezone, a.age_verified, a.mfa_required, a.created_at, a.updated_at, a.version
                            FROM identity_account a
                            JOIN identity_role_assignment r ON r.account_id = a.id
                            JOIN identity_coach_assignment ca ON ca.student_id = a.id
                            WHERE r.role = 'STUDENT'
                              AND ca.coach_id = :coachId
                              AND ca.revoked_at IS NULL
                              AND ca.valid_from <= :now
                              AND (ca.valid_to IS NULL OR ca.valid_to > :now)
                            ORDER BY a.created_at ASC, a.id ASC
                            LIMIT :limit
                            """)
                    .param("coachId", coachId)
                    .param("now", toOffset(now))
                    .param("limit", limitPlusOne)
                    .query(this::mapAccountRow)
                    .list();
        }
        return jdbc.sql(
                        """
                        SELECT a.id, a.email_normalized, a.display_name, a.password_hash, a.status,
                               a.locale, a.timezone, a.age_verified, a.mfa_required, a.created_at, a.updated_at, a.version
                        FROM identity_account a
                        JOIN identity_role_assignment r ON r.account_id = a.id
                        JOIN identity_coach_assignment ca ON ca.student_id = a.id
                        WHERE r.role = 'STUDENT'
                          AND ca.coach_id = :coachId
                          AND ca.revoked_at IS NULL
                          AND ca.valid_from <= :now
                          AND (ca.valid_to IS NULL OR ca.valid_to > :now)
                          AND (a.created_at > :cursorCreatedAt
                               OR (a.created_at = :cursorCreatedAt AND a.id > :cursorId))
                        ORDER BY a.created_at ASC, a.id ASC
                        LIMIT :limit
                        """)
                .param("coachId", coachId)
                .param("now", toOffset(now))
                .param("cursorCreatedAt", toOffset(cursorCreatedAt))
                .param("cursorId", cursorId)
                .param("limit", limitPlusOne)
                .query(this::mapAccountRow)
                .list();
    }

    private void syncRoles(UUID accountId, Set<Role> roles, Instant grantedAt) {
        jdbc.sql("DELETE FROM identity_role_assignment WHERE account_id = :accountId")
                .param("accountId", accountId)
                .update();
        for (Role role : roles) {
            jdbc.sql(
                            """
                            INSERT INTO identity_role_assignment (account_id, role, granted_at)
                            VALUES (:accountId, :role, :grantedAt)
                            """)
                    .param("accountId", accountId)
                    .param("role", role.name())
                    .param("grantedAt", toOffset(grantedAt))
                    .update();
        }
    }

    private Account mapAccountRow(ResultSet rs, int rowNum) throws SQLException {
        UUID id = rs.getObject("id", UUID.class);
        List<String> roleNames =
                jdbc.sql("SELECT role FROM identity_role_assignment WHERE account_id = :accountId")
                        .param("accountId", id)
                        .query(String.class)
                        .list();
        EnumSet<Role> roles = EnumSet.noneOf(Role.class);
        for (String name : roleNames) {
            roles.add(Role.valueOf(name));
        }
        return Account.reconstitute(
                id,
                new EmailAddress(rs.getString("email_normalized")),
                rs.getString("display_name"),
                rs.getString("password_hash"),
                AccountStatus.valueOf(rs.getString("status")),
                rs.getString("locale"),
                rs.getString("timezone"),
                rs.getBoolean("age_verified"),
                rs.getBoolean("mfa_required"),
                roles,
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
