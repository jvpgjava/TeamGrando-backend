package io.github.jvpgjava.teamgrando.identity.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class Account {

    public static final String DEFAULT_LOCALE = "pt-BR";
    public static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";
    private static final int MAX_DISPLAY_NAME_LENGTH = 120;

    private final UUID id;
    private final EmailAddress email;
    private String displayName;
    private String passwordHash;
    private AccountStatus status;
    private String locale;
    private String timezone;
    private boolean ageVerified;
    private boolean mfaRequired;
    private final Set<Role> roles;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    private Account(
            UUID id,
            EmailAddress email,
            String displayName,
            String passwordHash,
            AccountStatus status,
            String locale,
            String timezone,
            boolean ageVerified,
            boolean mfaRequired,
            Set<Role> roles,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.email = Objects.requireNonNull(email, "email");
        this.displayName = validateDisplayName(displayName);
        this.passwordHash = passwordHash;
        this.status = Objects.requireNonNull(status, "status");
        this.locale = validateLocale(locale);
        this.timezone = validateTimezone(timezone);
        this.ageVerified = ageVerified;
        this.mfaRequired = mfaRequired;
        if (roles == null || roles.isEmpty()) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Conta deve possuir ao menos um papel.");
        }
        this.roles = EnumSet.copyOf(roles);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.version = version;
    }

    public static Account createPendingStudent(
            UUID id, EmailAddress email, String displayName, Instant now) {
        return new Account(
                id,
                email,
                displayName,
                null,
                AccountStatus.PENDING_ACTIVATION,
                DEFAULT_LOCALE,
                DEFAULT_TIMEZONE,
                false,
                false,
                Set.of(Role.STUDENT),
                now,
                now,
                0L);
    }

    public static Account createActiveWithRoles(
            UUID id,
            EmailAddress email,
            String displayName,
            String passwordHash,
            Set<Role> roles,
            boolean ageVerified,
            Instant now) {
        boolean requiresMfa = roles.stream().anyMatch(Role::requiresMfa);
        return new Account(
                id,
                email,
                displayName,
                Objects.requireNonNull(passwordHash, "passwordHash"),
                AccountStatus.ACTIVE,
                DEFAULT_LOCALE,
                DEFAULT_TIMEZONE,
                ageVerified,
                requiresMfa,
                roles,
                now,
                now,
                0L);
    }

    public static Account reconstitute(
            UUID id,
            EmailAddress email,
            String displayName,
            String passwordHash,
            AccountStatus status,
            String locale,
            String timezone,
            boolean ageVerified,
            boolean mfaRequired,
            Set<Role> roles,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        return new Account(
                id,
                email,
                displayName,
                passwordHash,
                status,
                locale,
                timezone,
                ageVerified,
                mfaRequired,
                roles,
                createdAt,
                updatedAt,
                version);
    }

    public void activate(
            String newPasswordHash, boolean confirmedAdult, boolean adultOnlyPolicy, Instant now) {
        if (this.status != AccountStatus.PENDING_ACTIVATION) {
            throw new IdentityException(
                    ErrorCode.CONFLICT, "Conta já foi ativada ou não pode ser ativada.");
        }
        if (adultOnlyPolicy && !confirmedAdult) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Confirmação de maioridade (18+) é obrigatória na política vigente.");
        }
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "newPasswordHash");
        this.ageVerified = confirmedAdult;
        this.status = AccountStatus.ACTIVE;
        this.updatedAt = now;
    }

    public void updateProfile(
            String newDisplayName, String newLocale, String newTimezone, Instant now) {
        if (newDisplayName != null) {
            this.displayName = validateDisplayName(newDisplayName);
        }
        if (newLocale != null) {
            this.locale = validateLocale(newLocale);
        }
        if (newTimezone != null) {
            this.timezone = validateTimezone(newTimezone);
        }
        this.updatedAt = now;
    }

    public void changePassword(String newPasswordHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "newPasswordHash");
        this.updatedAt = now;
    }

    public void suspend(Instant now) {
        this.status = AccountStatus.SUSPENDED;
        this.updatedAt = now;
    }

    public void reactivate(Instant now) {
        if (this.passwordHash == null) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Conta ainda não ativou senha e não pode ser reativada diretamente.");
        }
        this.status = AccountStatus.ACTIVE;
        this.updatedAt = now;
    }

    public void replaceRoles(Set<Role> newRoles, Instant now) {
        if (newRoles == null || newRoles.isEmpty()) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Conta deve manter ao menos um papel.");
        }
        this.roles.clear();
        this.roles.addAll(newRoles);
        if (this.roles.stream().anyMatch(Role::requiresMfa)) {
            this.mfaRequired = true;
        }
        this.updatedAt = now;
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean isSuspended() {
        return status == AccountStatus.SUSPENDED;
    }

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public boolean isOwner() {
        return hasRole(Role.OWNER);
    }

    public UUID id() {
        return id;
    }

    public EmailAddress email() {
        return email;
    }

    public String displayName() {
        return displayName;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public AccountStatus status() {
        return status;
    }

    public String locale() {
        return locale;
    }

    public String timezone() {
        return timezone;
    }

    public boolean ageVerified() {
        return ageVerified;
    }

    public boolean mfaRequired() {
        return mfaRequired;
    }

    public Set<Role> roles() {
        return Collections.unmodifiableSet(roles);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }

    private static String validateDisplayName(String value) {
        if (value == null || value.isBlank()) {
            throw new IdentityException(
                    ErrorCode.VALIDATION_ERROR, "Nome de exibição é obrigatório.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_DISPLAY_NAME_LENGTH) {
            throw new IdentityException(
                    ErrorCode.VALIDATION_ERROR,
                    "Nome de exibição excede o limite de "
                            + MAX_DISPLAY_NAME_LENGTH
                            + " caracteres.");
        }
        return trimmed;
    }

    private static String validateLocale(String value) {
        if (value == null || value.isBlank() || !value.matches("^[a-z]{2}(-[A-Z]{2})?$")) {
            throw new IdentityException(
                    ErrorCode.VALIDATION_ERROR, "Locale inválido (use ex.: pt-BR).");
        }
        return value;
    }

    private static String validateTimezone(String value) {
        if (value == null || value.isBlank()) {
            throw new IdentityException(ErrorCode.VALIDATION_ERROR, "Timezone IANA é obrigatório.");
        }
        try {
            return ZoneId.of(value.trim()).getId();
        } catch (DateTimeException ex) {
            throw new IdentityException(ErrorCode.VALIDATION_ERROR, "Timezone IANA inválido.");
        }
    }
}
