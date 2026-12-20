package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.util.Objects;
import java.util.UUID;

public record PrescribedExercise(
        UUID id,
        UUID exerciseId,
        int ordinal,
        int targetSets,
        Integer repMin,
        Integer repMax,
        Integer durationSeconds,
        Integer restSeconds,
        String loadHint,
        String notes) {

    public PrescribedExercise {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(exerciseId, "exerciseId is required");
        if (ordinal < 1) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Ordem do exercício prescrito deve ser maior ou igual a 1.");
        }
        if (targetSets < 1 || targetSets > 30) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Número de séries alvo deve estar entre 1 e 30.");
        }
        if (repMin != null && (repMin < 0 || repMin > 500)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Repetições mínimas devem estar entre 0 e 500.");
        }
        if (repMax != null && (repMax < 0 || repMax > 500)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Repetições máximas devem estar entre 0 e 500.");
        }
        if (repMin != null && repMax != null && repMin > repMax) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Intervalo de repetições inválido: repMin não pode ser maior que repMax.");
        }
        if (durationSeconds != null && (durationSeconds < 1 || durationSeconds > 7200)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Duração prescrita deve estar entre 1 e 7200 segundos.");
        }
        if (restSeconds != null && (restSeconds < 0 || restSeconds > 1800)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Descanso prescrito deve estar entre 0 e 1800 segundos.");
        }
        if (repMin == null && repMax == null && durationSeconds == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Exercício prescrito deve informar faixa de repetições ou duração em"
                            + " segundos.");
        }
        loadHint = normalizeOptional(loadHint, 120, "loadHint");
        notes = normalizeOptional(notes, 500, "notes");
    }

    public PrescribedExercise copyForPublication() {
        return new PrescribedExercise(
                UUID.randomUUID(),
                exerciseId,
                ordinal,
                targetSets,
                repMin,
                repMax,
                durationSeconds,
                restSeconds,
                loadHint,
                notes);
    }

    public void validateAgainstModality(ExerciseModality modality) {
        if (modality == ExerciseModality.TIME) {
            if (durationSeconds == null || repMin != null || repMax != null) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Exercício da modalidade TIME deve prescrever durationSeconds e não"
                                + " repetições.");
            }
        } else if (repMin == null && repMax == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Exercício da modalidade "
                            + modality
                            + " deve prescrever faixa de repetições.");
        }
    }

    private static String normalizeOptional(String value, int maxLen, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLen) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Campo " + field + " excede o limite de " + maxLen + " caracteres.");
        }
        return trimmed;
    }
}
