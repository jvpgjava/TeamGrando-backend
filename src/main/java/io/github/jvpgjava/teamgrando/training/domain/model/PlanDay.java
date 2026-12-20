package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record PlanDay(
        UUID id, int ordinal, String name, String notes, List<PrescribedExercise> exercises) {

    public PlanDay {
        Objects.requireNonNull(id, "id is required");
        if (ordinal < 1 || ordinal > 14) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Ordem do dia deve estar entre 1 e 14.");
        }
        if (name == null || name.isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Nome do dia de treino é obrigatório.");
        }
        name = name.trim();
        if (name.length() > 120) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Nome do dia de treino excede o limite de 120 caracteres.");
        }
        if (notes != null) {
            notes = notes.isBlank() ? null : notes.trim();
            if (notes != null && notes.length() > 500) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Notas do dia de treino excedem o limite de 500 caracteres.");
            }
        }
        Objects.requireNonNull(exercises, "exercises is required");
        List<PrescribedExercise> sorted =
                exercises.stream()
                        .sorted(Comparator.comparingInt(PrescribedExercise::ordinal))
                        .toList();
        Set<Integer> ordinals = new HashSet<>();
        for (int i = 0; i < sorted.size(); i++) {
            int ord = sorted.get(i).ordinal();
            if (!ordinals.add(ord) || ord != i + 1) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Ordem dos exercícios no dia deve ser única e sequencial iniciando em 1.");
            }
        }
        exercises = List.copyOf(sorted);
    }

    public PlanDay copyForPublication() {
        List<PrescribedExercise> copiedExercises =
                exercises.stream().map(PrescribedExercise::copyForPublication).toList();
        return new PlanDay(UUID.randomUUID(), ordinal, name, notes, copiedExercises);
    }
}
