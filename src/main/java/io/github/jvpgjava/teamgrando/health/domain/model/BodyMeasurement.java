package io.github.jvpgjava.teamgrando.health.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class BodyMeasurement {

    private static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("500");
    private static final BigDecimal MIN_HEIGHT_CM = new BigDecimal("40");
    private static final BigDecimal MAX_HEIGHT_CM = new BigDecimal("280");
    private static final BigDecimal MIN_BODY_FAT_PCT = new BigDecimal("1");
    private static final BigDecimal MAX_BODY_FAT_PCT = new BigDecimal("75");
    private static final BigDecimal MAX_LEAN_MASS_KG = new BigDecimal("300");
    private static final BigDecimal MIN_WAIST_CM = new BigDecimal("20");
    private static final BigDecimal MAX_WAIST_CM = new BigDecimal("300");

    private final UUID id;
    private final UUID studentId;
    private Instant takenAt;
    private LocalDate localDate;
    private final String timezone;
    private BigDecimal weightKg;
    private BigDecimal heightCm;
    private BigDecimal bodyFatPct;
    private BigDecimal leanMassKg;
    private BigDecimal waistCm;
    private String method;
    private MeasurementSource source;
    private Set<HealthShareableField> sharedFields;
    private String note;
    private Instant deletedAt;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public BodyMeasurement(
            UUID id,
            UUID studentId,
            Instant takenAt,
            LocalDate localDate,
            String timezone,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPct,
            BigDecimal leanMassKg,
            BigDecimal waistCm,
            String method,
            MeasurementSource source,
            Set<HealthShareableField> sharedFields,
            String note,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.takenAt = Objects.requireNonNull(takenAt, "takenAt is required");
        this.localDate = Objects.requireNonNull(localDate, "localDate is required");
        this.timezone = validateTimezone(timezone);
        validatePlausibility(weightKg, heightCm, bodyFatPct, leanMassKg, waistCm);
        this.weightKg = weightKg;
        this.heightCm = heightCm;
        this.bodyFatPct = bodyFatPct;
        this.leanMassKg = leanMassKg;
        this.waistCm = waistCm;
        this.method = normalizeOptional(method, 64);
        this.source = Objects.requireNonNull(source, "source is required");
        this.sharedFields = sharedFields != null ? Set.copyOf(sharedFields) : Set.of();
        this.note = normalizeOptional(note, 500);
        this.deletedAt = deletedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static BodyMeasurement create(
            UUID studentId,
            Instant takenAt,
            String timezone,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPct,
            BigDecimal leanMassKg,
            BigDecimal waistCm,
            String method,
            MeasurementSource source,
            Set<HealthShareableField> sharedFields,
            String note,
            Instant now) {
        String validTz = validateTimezone(timezone);
        Instant effectiveTakenAt = takenAt != null ? takenAt : now;
        LocalDate effectiveDate = effectiveTakenAt.atZone(ZoneId.of(validTz)).toLocalDate();
        return new BodyMeasurement(
                UUID.randomUUID(),
                studentId,
                effectiveTakenAt,
                effectiveDate,
                validTz,
                weightKg,
                heightCm,
                bodyFatPct,
                leanMassKg,
                waistCm,
                method,
                source != null ? source : MeasurementSource.MANUAL,
                sharedFields != null ? Set.copyOf(sharedFields) : Set.of(),
                note,
                null,
                now,
                now,
                0L);
    }

    public void update(
            Instant newTakenAt,
            BigDecimal newWeightKg,
            boolean clearWeightKg,
            BigDecimal newHeightCm,
            boolean clearHeightCm,
            BigDecimal newBodyFatPct,
            boolean clearBodyFatPct,
            BigDecimal newLeanMassKg,
            boolean clearLeanMassKg,
            BigDecimal newWaistCm,
            boolean clearWaistCm,
            String newMethod,
            MeasurementSource newSource,
            Set<HealthShareableField> newSharedFields,
            String newNote,
            boolean clearNote,
            Instant now) {
        if (this.deletedAt != null) {
            throw new HealthException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Registro de medida não encontrado.");
        }
        BigDecimal nextWeight =
                clearWeightKg ? null : (newWeightKg != null ? newWeightKg : this.weightKg);
        BigDecimal nextHeight =
                clearHeightCm ? null : (newHeightCm != null ? newHeightCm : this.heightCm);
        BigDecimal nextBodyFat =
                clearBodyFatPct ? null : (newBodyFatPct != null ? newBodyFatPct : this.bodyFatPct);
        BigDecimal nextLeanMass =
                clearLeanMassKg ? null : (newLeanMassKg != null ? newLeanMassKg : this.leanMassKg);
        BigDecimal nextWaist =
                clearWaistCm ? null : (newWaistCm != null ? newWaistCm : this.waistCm);
        validatePlausibility(nextWeight, nextHeight, nextBodyFat, nextLeanMass, nextWaist);

        String nextMethod = newMethod != null ? normalizeOptional(newMethod, 64) : this.method;
        String nextNote =
                clearNote ? null : (newNote != null ? normalizeOptional(newNote, 500) : this.note);
        Instant nextTakenAt = newTakenAt != null ? newTakenAt : this.takenAt;
        LocalDate nextLocalDate = nextTakenAt.atZone(ZoneId.of(this.timezone)).toLocalDate();

        this.takenAt = nextTakenAt;
        this.localDate = nextLocalDate;
        this.weightKg = nextWeight;
        this.heightCm = nextHeight;
        this.bodyFatPct = nextBodyFat;
        this.leanMassKg = nextLeanMass;
        this.waistCm = nextWaist;
        this.method = nextMethod;
        if (newSource != null) {
            this.source = newSource;
        }
        if (newSharedFields != null) {
            this.sharedFields = Set.copyOf(newSharedFields);
        }
        this.note = nextNote;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void markDeleted(Instant now) {
        this.deletedAt = Objects.requireNonNull(now, "now is required");
        this.updatedAt = now;
    }

    private static void validatePlausibility(
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPct,
            BigDecimal leanMassKg,
            BigDecimal waistCm) {
        if (weightKg != null && (weightKg.signum() <= 0 || weightKg.compareTo(MAX_WEIGHT_KG) > 0)) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Peso informado fora da faixa física plausível (> 0 e <= 500 kg).");
        }
        if (heightCm != null
                && (heightCm.compareTo(MIN_HEIGHT_CM) < 0
                        || heightCm.compareTo(MAX_HEIGHT_CM) > 0)) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Altura informada fora da faixa física plausível (40 a 280 cm).");
        }
        if (bodyFatPct != null
                && (bodyFatPct.compareTo(MIN_BODY_FAT_PCT) < 0
                        || bodyFatPct.compareTo(MAX_BODY_FAT_PCT) > 0)) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Percentual de gordura fora da faixa física plausível (1 a 75%).");
        }
        if (leanMassKg != null
                && (leanMassKg.signum() <= 0 || leanMassKg.compareTo(MAX_LEAN_MASS_KG) > 0)) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Massa magra fora da faixa física plausível (> 0 e <= 300 kg).");
        }
        if (waistCm != null
                && (waistCm.compareTo(MIN_WAIST_CM) < 0 || waistCm.compareTo(MAX_WAIST_CM) > 0)) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Medida de cintura fora da faixa física plausível (20 a 300 cm).");
        }
    }

    private static String validateTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA é obrigatório.");
        }
        String trimmed = timezone.trim();
        try {
            ZoneId.of(trimmed);
            return trimmed;
        } catch (DateTimeException ex) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA inválido: " + trimmed);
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

    public Instant takenAt() {
        return takenAt;
    }

    public LocalDate localDate() {
        return localDate;
    }

    public String timezone() {
        return timezone;
    }

    public BigDecimal weightKg() {
        return weightKg;
    }

    public BigDecimal heightCm() {
        return heightCm;
    }

    public BigDecimal bodyFatPct() {
        return bodyFatPct;
    }

    public BigDecimal leanMassKg() {
        return leanMassKg;
    }

    public BigDecimal waistCm() {
        return waistCm;
    }

    public String method() {
        return method;
    }

    public MeasurementSource source() {
        return source;
    }

    public Set<HealthShareableField> sharedFields() {
        return sharedFields;
    }

    public String note() {
        return note;
    }

    public Instant deletedAt() {
        return deletedAt;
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
