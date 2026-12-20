package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class Exercise {

    private final UUID id;
    private String name;
    private String muscleGroup;
    private ExerciseModality modality;
    private ExerciseUnit unit;
    private String instructions;
    private String accessibilityCaption;
    private String mediaSource;
    private String mediaLicense;
    private UUID mediaAssetId;
    private boolean mediaRequired;
    private boolean archived;
    private Instant archivedAt;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public Exercise(
            UUID id,
            String name,
            String muscleGroup,
            ExerciseModality modality,
            ExerciseUnit unit,
            String instructions,
            String accessibilityCaption,
            String mediaSource,
            String mediaLicense,
            UUID mediaAssetId,
            boolean mediaRequired,
            boolean archived,
            Instant archivedAt,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.name = normalizeRequiredText(name, "name", 140);
        this.muscleGroup = normalizeRequiredText(muscleGroup, "muscleGroup", 80);
        this.modality = Objects.requireNonNull(modality, "modality is required");
        this.unit = Objects.requireNonNull(unit, "unit is required");
        validateModalityAndUnit(this.modality, this.unit);
        this.instructions = normalizeRequiredText(instructions, "instructions", 2000);
        this.accessibilityCaption = normalizeOptionalText(accessibilityCaption, 500);
        this.mediaSource = normalizeOptionalText(mediaSource, 200);
        this.mediaLicense = normalizeOptionalText(mediaLicense, 120);
        this.mediaAssetId = mediaAssetId;
        this.mediaRequired = mediaRequired;
        validateMediaMetadata(
                this.mediaAssetId,
                this.mediaLicense,
                this.accessibilityCaption,
                this.mediaRequired);
        this.archived = archived;
        this.archivedAt = archivedAt;
        this.createdBy = Objects.requireNonNull(createdBy, "createdBy is required");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static Exercise create(
            String name,
            String muscleGroup,
            ExerciseModality modality,
            ExerciseUnit unit,
            String instructions,
            String accessibilityCaption,
            String mediaSource,
            String mediaLicense,
            UUID mediaAssetId,
            boolean mediaRequired,
            UUID createdBy,
            Instant now) {
        return new Exercise(
                UUID.randomUUID(),
                name,
                muscleGroup,
                modality,
                unit,
                instructions,
                accessibilityCaption,
                mediaSource,
                mediaLicense,
                mediaAssetId,
                mediaRequired,
                false,
                null,
                createdBy,
                now,
                now,
                0L);
    }

    public void update(
            String name,
            String muscleGroup,
            ExerciseModality modality,
            ExerciseUnit unit,
            String instructions,
            String accessibilityCaption,
            String mediaSource,
            String mediaLicense,
            UUID mediaAssetId,
            boolean clearMediaAsset,
            Boolean mediaRequired,
            Boolean archived,
            Instant now) {
        String nextName = name != null ? normalizeRequiredText(name, "name", 140) : this.name;
        String nextMuscle =
                muscleGroup != null
                        ? normalizeRequiredText(muscleGroup, "muscleGroup", 80)
                        : this.muscleGroup;
        ExerciseModality nextModality = modality != null ? modality : this.modality;
        ExerciseUnit nextUnit = unit != null ? unit : this.unit;
        validateModalityAndUnit(nextModality, nextUnit);

        String nextInstructions =
                instructions != null
                        ? normalizeRequiredText(instructions, "instructions", 2000)
                        : this.instructions;
        String nextCaption =
                accessibilityCaption != null
                        ? normalizeOptionalText(accessibilityCaption, 500)
                        : this.accessibilityCaption;
        String nextSource =
                mediaSource != null ? normalizeOptionalText(mediaSource, 200) : this.mediaSource;
        String nextLicense =
                mediaLicense != null ? normalizeOptionalText(mediaLicense, 120) : this.mediaLicense;
        UUID nextMediaId =
                clearMediaAsset ? null : (mediaAssetId != null ? mediaAssetId : this.mediaAssetId);
        boolean nextMediaRequired = mediaRequired != null ? mediaRequired : this.mediaRequired;

        validateMediaMetadata(nextMediaId, nextLicense, nextCaption, nextMediaRequired);

        this.name = nextName;
        this.muscleGroup = nextMuscle;
        this.modality = nextModality;
        this.unit = nextUnit;
        this.instructions = nextInstructions;
        this.accessibilityCaption = nextCaption;
        this.mediaSource = nextSource;
        this.mediaLicense = nextLicense;
        this.mediaAssetId = nextMediaId;
        this.mediaRequired = nextMediaRequired;
        if (archived != null && archived != this.archived) {
            this.archived = archived;
            this.archivedAt = archived ? now : null;
        }
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public static void validateModalityAndUnit(ExerciseModality modality, ExerciseUnit unit) {
        boolean valid =
                switch (modality) {
                    case EXTERNAL_WEIGHT, ASSISTED -> unit == ExerciseUnit.KG;
                    case BODYWEIGHT -> unit == ExerciseUnit.REPS || unit == ExerciseUnit.KG;
                    case TIME -> unit == ExerciseUnit.SECONDS;
                };
        if (!valid) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Combinação inválida entre modalidade "
                            + modality
                            + " e unidade "
                            + unit
                            + ".");
        }
    }

    private static void validateMediaMetadata(
            UUID mediaAssetId, String mediaLicense, String caption, boolean mediaRequired) {
        if (mediaAssetId != null && (mediaLicense == null || mediaLicense.isBlank())) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Licença de uso da mídia é obrigatória quando há mídia vinculada ao"
                            + " exercício.");
        }
        if (mediaAssetId != null && (caption == null || caption.isBlank())) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Legenda ou descrição acessível é obrigatória quando há mídia vinculada ao"
                            + " exercício.");
        }
        if (mediaRequired && mediaAssetId == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Exercício marcado com mídia obrigatória deve possuir mediaAssetId.");
        }
    }

    private static String normalizeRequiredText(String raw, String field, int maxLen) {
        if (raw == null || raw.isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Campo obrigatório ausente: " + field + ".");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Campo " + field + " excede o tamanho máximo de " + maxLen + " caracteres.");
        }
        return trimmed;
    }

    private static String normalizeOptionalText(String raw, int maxLen) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Texto excede o tamanho máximo de " + maxLen + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String muscleGroup() {
        return muscleGroup;
    }

    public ExerciseModality modality() {
        return modality;
    }

    public ExerciseUnit unit() {
        return unit;
    }

    public String instructions() {
        return instructions;
    }

    public String accessibilityCaption() {
        return accessibilityCaption;
    }

    public String mediaSource() {
        return mediaSource;
    }

    public String mediaLicense() {
        return mediaLicense;
    }

    public UUID mediaAssetId() {
        return mediaAssetId;
    }

    public boolean mediaRequired() {
        return mediaRequired;
    }

    public boolean archived() {
        return archived;
    }

    public Instant archivedAt() {
        return archivedAt;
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

    public long version() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
