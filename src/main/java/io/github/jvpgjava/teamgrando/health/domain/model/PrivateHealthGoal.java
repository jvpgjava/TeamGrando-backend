package io.github.jvpgjava.teamgrando.health.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public final class PrivateHealthGoal {

    private final UUID id;
    private final UUID studentId;
    private final HealthGoalKind kind;
    private String title;
    private BigDecimal privateTargetValue;
    private String unit;
    private HealthGoalStatus status;
    private final LocalDate startDate;
    private LocalDate targetDate;
    private String note;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public PrivateHealthGoal(
            UUID id,
            UUID studentId,
            HealthGoalKind kind,
            String title,
            BigDecimal privateTargetValue,
            String unit,
            HealthGoalStatus status,
            LocalDate startDate,
            LocalDate targetDate,
            String note,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.kind = Objects.requireNonNull(kind, "kind is required");
        this.title = validateTitle(title);
        validateTarget(privateTargetValue);
        this.privateTargetValue = privateTargetValue;
        this.unit = normalizeOptional(unit, 24);
        this.status = Objects.requireNonNull(status, "status is required");
        this.startDate = Objects.requireNonNull(startDate, "startDate is required");
        validateDateRange(startDate, targetDate);
        this.targetDate = targetDate;
        this.note = normalizeOptional(note, 500);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static PrivateHealthGoal create(
            UUID studentId,
            HealthGoalKind kind,
            String title,
            BigDecimal privateTargetValue,
            String unit,
            LocalDate startDate,
            LocalDate targetDate,
            String note,
            Instant now) {
        return new PrivateHealthGoal(
                UUID.randomUUID(),
                studentId,
                kind,
                title,
                privateTargetValue,
                unit,
                HealthGoalStatus.ACTIVE,
                startDate,
                targetDate,
                note,
                now,
                now,
                0L);
    }

    public void update(
            String newTitle,
            BigDecimal newTargetValue,
            boolean clearTargetValue,
            String newUnit,
            HealthGoalStatus newStatus,
            LocalDate newTargetDate,
            boolean clearTargetDate,
            String newNote,
            boolean clearNote,
            Instant now) {
        String nextTitle = newTitle != null ? validateTitle(newTitle) : this.title;
        BigDecimal nextTarget =
                clearTargetValue
                        ? null
                        : (newTargetValue != null ? newTargetValue : this.privateTargetValue);
        validateTarget(nextTarget);
        LocalDate nextTargetDate =
                clearTargetDate ? null : (newTargetDate != null ? newTargetDate : this.targetDate);
        validateDateRange(this.startDate, nextTargetDate);
        String nextUnit = newUnit != null ? normalizeOptional(newUnit, 24) : this.unit;
        String nextNote =
                clearNote ? null : (newNote != null ? normalizeOptional(newNote, 500) : this.note);

        this.title = nextTitle;
        this.privateTargetValue = nextTarget;
        this.unit = nextUnit;
        if (newStatus != null) {
            this.status = newStatus;
        }
        this.targetDate = nextTargetDate;
        this.note = nextNote;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    private static String validateTitle(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Título do objetivo pessoal é obrigatório.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 160) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Título do objetivo pessoal excede o limite de 160 caracteres.");
        }
        return trimmed;
    }

    private static void validateTarget(BigDecimal value) {
        if (value != null && value.signum() < 0) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Valor numérico do objetivo privado não pode ser negativo.");
        }
    }

    private static void validateDateRange(LocalDate start, LocalDate end) {
        if (end != null && end.isBefore(start)) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Data alvo não pode ser anterior à data de início.");
        }
    }

    private static String normalizeOptional(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Texto excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public HealthGoalKind kind() {
        return kind;
    }

    public String title() {
        return title;
    }

    public BigDecimal privateTargetValue() {
        return privateTargetValue;
    }

    public String unit() {
        return unit;
    }

    public HealthGoalStatus status() {
        return status;
    }

    public LocalDate startDate() {
        return startDate;
    }

    public LocalDate targetDate() {
        return targetDate;
    }

    public String note() {
        return note;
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

    public void setVersion(long version) {
        this.version = version;
    }
}
