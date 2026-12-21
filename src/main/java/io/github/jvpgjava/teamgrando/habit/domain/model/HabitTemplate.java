package io.github.jvpgjava.teamgrando.habit.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public final class HabitTemplate {

    private final UUID id;
    private final String code;
    private final String title;
    private final String description;
    private final HabitFrequency frequency;
    private final ProofPolicy proofPolicy;
    private final String accessibleAlternative;
    private final boolean autoApprove;
    private final boolean active;
    private final UUID createdBy;
    private final Instant createdAt;
    private final Instant updatedAt;

    public HabitTemplate(
            UUID id,
            String code,
            String title,
            String description,
            HabitFrequency frequency,
            ProofPolicy proofPolicy,
            String accessibleAlternative,
            boolean autoApprove,
            boolean active,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.code = normalizeCode(code);
        this.title = normalizeRequired(title, "title", 140);
        this.description = normalizeRequired(description, "description", 500);
        this.frequency = Objects.requireNonNull(frequency, "frequency is required");
        this.proofPolicy = Objects.requireNonNull(proofPolicy, "proofPolicy is required");
        this.accessibleAlternative = normalizeOptional(accessibleAlternative, 300);
        if (this.proofPolicy == ProofPolicy.REQUIRED_WITH_ALTERNATIVE
                && this.accessibleAlternative == null) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Templates com prova obrigatória devem fornecer uma alternativa acessível"
                            + " (nunca exigir foto corporal obrigatória).");
        }
        this.autoApprove = autoApprove;
        this.active = active;
        this.createdBy = createdBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
    }

    public static HabitTemplate create(
            String code,
            String title,
            String description,
            HabitFrequency frequency,
            ProofPolicy proofPolicy,
            String accessibleAlternative,
            boolean autoApprove,
            UUID createdBy,
            Instant now) {
        return new HabitTemplate(
                UUID.randomUUID(),
                code,
                title,
                description,
                frequency,
                proofPolicy,
                accessibleAlternative,
                autoApprove,
                true,
                createdBy,
                now,
                now);
    }

    private static String normalizeCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Código do template é obrigatório.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 64 || !normalized.matches("^[A-Z0-9_\\-]+$")) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Código do template deve conter apenas A-Z, 0-9, '_' ou '-'.");
        }
        return normalized;
    }

    private static String normalizeRequired(String raw, String field, int max) {
        if (raw == null || raw.isBlank()) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Campo obrigatório ausente: " + field + ".");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Campo " + field + " excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    private static String normalizeOptional(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Texto excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public HabitFrequency frequency() {
        return frequency;
    }

    public ProofPolicy proofPolicy() {
        return proofPolicy;
    }

    public String accessibleAlternative() {
        return accessibleAlternative;
    }

    public boolean autoApprove() {
        return autoApprove;
    }

    public boolean active() {
        return active;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
