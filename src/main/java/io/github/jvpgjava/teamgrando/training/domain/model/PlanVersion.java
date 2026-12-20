package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class PlanVersion {

    private final UUID id;
    private final UUID planId;
    private final int versionNumber;
    private PlanVersionStatus status;
    private String titleSnapshot;
    private String descriptionSnapshot;
    private final UUID publishIdempotencyKey;
    private final Instant publishedAt;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;
    private List<PlanDay> days;

    public PlanVersion(
            UUID id,
            UUID planId,
            int versionNumber,
            PlanVersionStatus status,
            String titleSnapshot,
            String descriptionSnapshot,
            UUID publishIdempotencyKey,
            Instant publishedAt,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version,
            List<PlanDay> days) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.planId = Objects.requireNonNull(planId, "planId is required");
        this.status = Objects.requireNonNull(status, "status is required");
        if (status == PlanVersionStatus.DRAFT && versionNumber != 0) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Versão DRAFT deve possuir versionNumber = 0.");
        }
        if (status != PlanVersionStatus.DRAFT && versionNumber < 1) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Versão publicada/arquivada deve possuir versionNumber >= 1.");
        }
        this.versionNumber = versionNumber;
        this.titleSnapshot = normalizeTitle(titleSnapshot);
        this.descriptionSnapshot = normalizeDescription(descriptionSnapshot);
        this.publishIdempotencyKey = publishIdempotencyKey;
        this.publishedAt = publishedAt;
        this.createdBy = Objects.requireNonNull(createdBy, "createdBy is required");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
        this.days = validateAndSortDays(days);
    }

    public static PlanVersion createInitialDraft(
            UUID planId, String title, String description, UUID createdBy, Instant now) {
        return new PlanVersion(
                UUID.randomUUID(),
                planId,
                0,
                PlanVersionStatus.DRAFT,
                title,
                description,
                null,
                null,
                createdBy,
                now,
                now,
                0L,
                List.of());
    }

    public void updateDraft(
            String title, String description, List<PlanDay> updatedDays, Instant now) {
        if (this.status != PlanVersionStatus.DRAFT) {
            throw new TrainingException(
                    ErrorCode.CONFLICT,
                    "Versões publicadas ou arquivadas são imutáveis e não podem ser alteradas.");
        }
        if (title != null) {
            this.titleSnapshot = normalizeTitle(title);
        }
        if (description != null) {
            this.descriptionSnapshot = normalizeDescription(description);
        }
        this.days = validateAndSortDays(updatedDays);
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public PlanVersion createPublishedSnapshot(
            int nextVersionNumber, UUID idempotencyKey, UUID actorId, Instant now) {
        if (this.status != PlanVersionStatus.DRAFT) {
            throw new TrainingException(
                    ErrorCode.CONFLICT, "Somente um rascunho pode ser publicado.");
        }
        if (this.days.isEmpty()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Plano deve conter ao menos um dia de treino para ser publicado.");
        }
        for (PlanDay day : this.days) {
            if (day.exercises().isEmpty()) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Cada dia do plano deve conter ao menos um exercício prescrito para"
                                + " publicação.");
            }
        }
        List<PlanDay> copiedDays = this.days.stream().map(PlanDay::copyForPublication).toList();
        return new PlanVersion(
                UUID.randomUUID(),
                this.planId,
                nextVersionNumber,
                PlanVersionStatus.PUBLISHED,
                this.titleSnapshot,
                this.descriptionSnapshot,
                Objects.requireNonNull(idempotencyKey, "idempotencyKey is required"),
                now,
                actorId,
                now,
                now,
                0L,
                copiedDays);
    }

    public void archive(Instant now) {
        if (this.status != PlanVersionStatus.PUBLISHED) {
            throw new TrainingException(
                    ErrorCode.CONFLICT, "Somente versões publicadas podem ser arquivadas.");
        }
        this.status = PlanVersionStatus.ARCHIVED;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    private static List<PlanDay> validateAndSortDays(List<PlanDay> rawDays) {
        Objects.requireNonNull(rawDays, "days is required");
        List<PlanDay> sorted =
                rawDays.stream().sorted(Comparator.comparingInt(PlanDay::ordinal)).toList();
        Set<Integer> ordinals = new HashSet<>();
        for (int i = 0; i < sorted.size(); i++) {
            int ord = sorted.get(i).ordinal();
            if (!ordinals.add(ord) || ord != i + 1) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Ordem dos dias do plano deve ser única e sequencial iniciando em 1.");
            }
        }
        return List.copyOf(sorted);
    }

    private static String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Título do plano é obrigatório.");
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

    public UUID planId() {
        return planId;
    }

    public int versionNumber() {
        return versionNumber;
    }

    public PlanVersionStatus status() {
        return status;
    }

    public String titleSnapshot() {
        return titleSnapshot;
    }

    public String descriptionSnapshot() {
        return descriptionSnapshot;
    }

    public UUID publishIdempotencyKey() {
        return publishIdempotencyKey;
    }

    public Instant publishedAt() {
        return publishedAt;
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

    public List<PlanDay> days() {
        return days;
    }
}
