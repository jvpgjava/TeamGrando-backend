package io.github.jvpgjava.teamgrando.habit.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

public final class HabitGoal {

    private final UUID id;
    private final UUID studentId;
    private final UUID templateId;
    private String title;
    private final HabitFrequency frequency;
    private String timezone;
    private final ProofPolicy proofPolicy;
    private HabitGoalStatus status;
    private final LocalDate startDate;
    private LocalDate endDate;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public HabitGoal(
            UUID id,
            UUID studentId,
            UUID templateId,
            String title,
            HabitFrequency frequency,
            String timezone,
            ProofPolicy proofPolicy,
            HabitGoalStatus status,
            LocalDate startDate,
            LocalDate endDate,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.templateId = Objects.requireNonNull(templateId, "templateId is required");
        this.title = normalizeTitle(title);
        this.frequency = Objects.requireNonNull(frequency, "frequency is required");
        this.timezone = validateTimezone(timezone);
        this.proofPolicy = Objects.requireNonNull(proofPolicy, "proofPolicy is required");
        this.status = Objects.requireNonNull(status, "status is required");
        this.startDate = Objects.requireNonNull(startDate, "startDate is required");
        validateDateRange(startDate, endDate);
        this.endDate = endDate;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static HabitGoal create(
            UUID studentId,
            HabitTemplate template,
            String customTitle,
            String timezone,
            LocalDate startDate,
            LocalDate endDate,
            Instant now) {
        String title =
                customTitle != null && !customTitle.isBlank() ? customTitle : template.title();
        return new HabitGoal(
                UUID.randomUUID(),
                studentId,
                template.id(),
                title,
                template.frequency(),
                timezone,
                template.proofPolicy(),
                HabitGoalStatus.ACTIVE,
                startDate,
                endDate,
                now,
                now,
                0L);
    }

    public void update(
            String title,
            String timezone,
            HabitGoalStatus status,
            LocalDate endDate,
            boolean clearEndDate,
            Instant now) {
        String nextTitle = title != null ? normalizeTitle(title) : this.title;
        String nextTz = timezone != null ? validateTimezone(timezone) : this.timezone;
        LocalDate nextEnd = clearEndDate ? null : (endDate != null ? endDate : this.endDate);
        validateDateRange(this.startDate, nextEnd);
        this.title = nextTitle;
        this.timezone = nextTz;
        if (status != null) {
            this.status = status;
        }
        this.endDate = nextEnd;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public boolean isDateWithinGoalWindow(LocalDate localDate) {
        if (localDate.isBefore(startDate)) {
            return false;
        }
        return endDate == null || !localDate.isAfter(endDate);
    }

    private static String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Título do hábito é obrigatório.");
        }
        String trimmed = title.trim();
        if (trimmed.length() > 140) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Título do hábito excede o limite de 140 caracteres.");
        }
        return trimmed;
    }

    private static String validateTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA é obrigatório.");
        }
        String trimmed = timezone.trim();
        try {
            ZoneId.of(trimmed);
            return trimmed;
        } catch (DateTimeException ex) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA inválido: " + trimmed);
        }
    }

    private static void validateDateRange(LocalDate start, LocalDate end) {
        if (end != null && end.isBefore(start)) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Data final do hábito não pode ser anterior à data inicial.");
        }
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public UUID templateId() {
        return templateId;
    }

    public String title() {
        return title;
    }

    public HabitFrequency frequency() {
        return frequency;
    }

    public String timezone() {
        return timezone;
    }

    public ProofPolicy proofPolicy() {
        return proofPolicy;
    }

    public HabitGoalStatus status() {
        return status;
    }

    public LocalDate startDate() {
        return startDate;
    }

    public LocalDate endDate() {
        return endDate;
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
