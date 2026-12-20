package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class TrainingPlan {

    private final UUID id;
    private final UUID coachId;
    private String title;
    private String description;
    private boolean archived;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public TrainingPlan(
            UUID id,
            UUID coachId,
            String title,
            String description,
            boolean archived,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.coachId = Objects.requireNonNull(coachId, "coachId is required");
        this.title = normalizeTitle(title);
        this.description = normalizeDescription(description);
        this.archived = archived;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static TrainingPlan create(UUID coachId, String title, String description, Instant now) {
        return new TrainingPlan(
                UUID.randomUUID(), coachId, title, description, false, now, now, 0L);
    }

    public void updateMetadata(String title, String description, Instant now) {
        if (title != null) {
            this.title = normalizeTitle(title);
        }
        if (description != null) {
            this.description = normalizeDescription(description);
        }
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void archive(Instant now) {
        this.archived = true;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    private static String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Título do plano de treino é obrigatório.");
        }
        String trimmed = title.trim();
        if (trimmed.length() > 140) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Título do plano excede o limite de 140 caracteres.");
        }
        return trimmed;
    }

    private static String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String trimmed = description.trim();
        if (trimmed.length() > 1000) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Descrição do plano excede o limite de 1000 caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID coachId() {
        return coachId;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public boolean archived() {
        return archived;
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
