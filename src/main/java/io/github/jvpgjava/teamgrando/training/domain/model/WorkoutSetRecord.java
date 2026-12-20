package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class WorkoutSetRecord {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal MAX_LOAD_KG = new BigDecimal("2000.00");
    private static final BigDecimal MIN_RPE = new BigDecimal("1.0");
    private static final BigDecimal MAX_RPE = new BigDecimal("10.0");
    private static final BigDecimal TWO = new BigDecimal("2");

    private final UUID id;
    private final UUID sessionId;
    private final UUID prescribedExerciseId;
    private final UUID exerciseId;
    private final int ordinal;
    private Integer reps;
    private BigDecimal loadKg;
    private LoadMode loadMode;
    private Integer durationSeconds;
    private BigDecimal rpe;
    private boolean warmup;
    private boolean skipped;
    private String skipReason;
    private String note;
    private final UUID clientId;
    private final UUID idempotencyKey;
    private Instant deletedAt;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public WorkoutSetRecord(
            UUID id,
            UUID sessionId,
            UUID prescribedExerciseId,
            UUID exerciseId,
            int ordinal,
            Integer reps,
            BigDecimal loadKg,
            LoadMode loadMode,
            Integer durationSeconds,
            BigDecimal rpe,
            boolean warmup,
            boolean skipped,
            String skipReason,
            String note,
            UUID clientId,
            UUID idempotencyKey,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId is required");
        this.prescribedExerciseId =
                Objects.requireNonNull(prescribedExerciseId, "prescribedExerciseId is required");
        this.exerciseId = Objects.requireNonNull(exerciseId, "exerciseId is required");
        if (ordinal < 1 || ordinal > 50) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Ordem da série deve estar entre 1 e 50.");
        }
        this.ordinal = ordinal;
        this.reps = validateReps(reps);
        this.loadKg = validateLoadKg(loadKg);
        this.loadMode = Objects.requireNonNull(loadMode, "loadMode is required");
        this.durationSeconds = validateDuration(durationSeconds);
        this.rpe = validateRpe(rpe);
        this.warmup = warmup;
        this.skipped = skipped;
        this.skipReason = normalizeOptional(skipReason, 300, "skipReason");
        this.note = normalizeOptional(note, 500, "note");
        validateLoadModeCoherence(this.loadMode, this.loadKg);
        this.clientId = Objects.requireNonNull(clientId, "clientId is required");
        this.idempotencyKey = idempotencyKey;
        this.deletedAt = deletedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static WorkoutSetRecord create(
            UUID sessionId,
            UUID prescribedExerciseId,
            UUID exerciseId,
            ExerciseModality modality,
            int ordinal,
            Integer reps,
            BigDecimal loadKg,
            LoadMode loadMode,
            Integer durationSeconds,
            BigDecimal rpe,
            boolean warmup,
            boolean skipped,
            String skipReason,
            String note,
            UUID clientId,
            UUID idempotencyKey,
            Instant now) {
        LoadMode resolvedMode = loadMode != null ? loadMode : defaultLoadMode(modality);
        WorkoutSetRecord record =
                new WorkoutSetRecord(
                        UUID.randomUUID(),
                        sessionId,
                        prescribedExerciseId,
                        exerciseId,
                        ordinal,
                        reps,
                        loadKg,
                        resolvedMode,
                        durationSeconds,
                        rpe,
                        warmup,
                        skipped,
                        skipReason,
                        note,
                        clientId,
                        idempotencyKey,
                        null,
                        now,
                        now,
                        0L);
        record.validateAgainstModality(modality);
        return record;
    }

    public void update(
            ExerciseModality modality,
            Integer reps,
            boolean clearReps,
            BigDecimal loadKg,
            boolean clearLoadKg,
            LoadMode loadMode,
            Integer durationSeconds,
            boolean clearDurationSeconds,
            BigDecimal rpe,
            boolean clearRpe,
            Boolean warmup,
            Boolean skipped,
            String skipReason,
            String note,
            Instant now) {
        if (this.deletedAt != null) {
            throw new TrainingException(
                    ErrorCode.CONFLICT, "Série removida não pode ser atualizada.");
        }
        Integer nextReps = clearReps ? null : (reps != null ? validateReps(reps) : this.reps);
        BigDecimal nextLoad =
                clearLoadKg ? null : (loadKg != null ? validateLoadKg(loadKg) : this.loadKg);
        LoadMode nextMode = loadMode != null ? loadMode : this.loadMode;
        Integer nextDuration =
                clearDurationSeconds
                        ? null
                        : (durationSeconds != null
                                ? validateDuration(durationSeconds)
                                : this.durationSeconds);
        BigDecimal nextRpe = clearRpe ? null : (rpe != null ? validateRpe(rpe) : this.rpe);
        boolean nextWarmup = warmup != null ? warmup : this.warmup;
        boolean nextSkipped = skipped != null ? skipped : this.skipped;
        String nextSkipReason =
                skipReason != null
                        ? normalizeOptional(skipReason, 300, "skipReason")
                        : this.skipReason;
        String nextNote = note != null ? normalizeOptional(note, 500, "note") : this.note;

        validateLoadModeCoherence(nextMode, nextLoad);
        validateModalityMetrics(modality, nextReps, nextDuration, nextSkipped);

        this.reps = nextReps;
        this.loadKg = nextLoad;
        this.loadMode = nextMode;
        this.durationSeconds = nextDuration;
        this.rpe = nextRpe;
        this.warmup = nextWarmup;
        this.skipped = nextSkipped;
        this.skipReason = nextSkipReason;
        this.note = nextNote;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void markDeleted(Instant now) {
        if (this.deletedAt == null) {
            this.deletedAt = Objects.requireNonNull(now, "now is required");
            this.updatedAt = now;
        }
    }

    public void validateAgainstModality(ExerciseModality modality) {
        validateModalityMetrics(modality, this.reps, this.durationSeconds, this.skipped);
    }

    public BigDecimal normalizedTotalLoadKg() {
        if (this.loadKg == null) {
            return null;
        }
        return this.loadMode == LoadMode.PER_SIDE
                ? this.loadKg.multiply(TWO).setScale(2, RoundingMode.HALF_UP)
                : this.loadKg;
    }

    private static LoadMode defaultLoadMode(ExerciseModality modality) {
        return switch (modality) {
            case EXTERNAL_WEIGHT -> LoadMode.TOTAL;
            case BODYWEIGHT, TIME -> LoadMode.BODYWEIGHT_ONLY;
            case ASSISTED -> LoadMode.ASSISTED;
        };
    }

    private static void validateLoadModeCoherence(LoadMode mode, BigDecimal loadKg) {
        if (mode == LoadMode.PER_SIDE && loadKg == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Modo PER_SIDE exige informar o valor de loadKg (ou 0 quando sem carga).");
        }
    }

    private static void validateModalityMetrics(
            ExerciseModality modality, Integer reps, Integer durationSeconds, boolean skipped) {
        if (modality == ExerciseModality.TIME) {
            if (reps != null) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Exercício da modalidade TIME não aceita reps; registre durationSeconds.");
            }
            if (!skipped && durationSeconds == null) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Série não pulada da modalidade TIME exige informar durationSeconds.");
            }
        } else if (!skipped && reps == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Série não pulada da modalidade " + modality + " exige informar reps.");
        }
    }

    private static Integer validateReps(Integer reps) {
        if (reps != null && (reps < 0 || reps > 500)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Repetições executadas devem estar entre 0 e 500.");
        }
        return reps;
    }

    private static BigDecimal validateLoadKg(BigDecimal loadKg) {
        if (loadKg == null) {
            return null;
        }
        if (loadKg.compareTo(ZERO) < 0 || loadKg.compareTo(MAX_LOAD_KG) > 0) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Carga em kg deve estar entre 0 e 2000.");
        }
        return loadKg.setScale(2, RoundingMode.HALF_UP);
    }

    private static Integer validateDuration(Integer durationSeconds) {
        if (durationSeconds != null && (durationSeconds < 0 || durationSeconds > 7200)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Duração executada deve estar entre 0 e 7200 segundos.");
        }
        return durationSeconds;
    }

    private static BigDecimal validateRpe(BigDecimal rpe) {
        if (rpe == null) {
            return null;
        }
        if (rpe.compareTo(MIN_RPE) < 0 || rpe.compareTo(MAX_RPE) > 0) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "RPE deve estar entre 1.0 e 10.0.");
        }
        return rpe.setScale(1, RoundingMode.HALF_UP);
    }

    private static String normalizeOptional(String raw, int maxLen, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Campo " + field + " excede o tamanho máximo de " + maxLen + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID sessionId() {
        return sessionId;
    }

    public UUID prescribedExerciseId() {
        return prescribedExerciseId;
    }

    public UUID exerciseId() {
        return exerciseId;
    }

    public int ordinal() {
        return ordinal;
    }

    public Integer reps() {
        return reps;
    }

    public BigDecimal loadKg() {
        return loadKg;
    }

    public LoadMode loadMode() {
        return loadMode;
    }

    public Integer durationSeconds() {
        return durationSeconds;
    }

    public BigDecimal rpe() {
        return rpe;
    }

    public boolean warmup() {
        return warmup;
    }

    public boolean skipped() {
        return skipped;
    }

    public String skipReason() {
        return skipReason;
    }

    public String note() {
        return note;
    }

    public UUID clientId() {
        return clientId;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public Instant deletedAt() {
        return deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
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
