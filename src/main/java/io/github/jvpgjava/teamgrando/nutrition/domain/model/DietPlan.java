package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class DietPlan {

    private final UUID id;
    private final UUID studentId;
    private final UUID nutritionistId;
    private final String professionalRegistry;
    private final String title;
    private final String notes;
    private final DietPlanSource source;
    private final int versionNumber;
    private DietPlanStatus status;
    private final LocalDate validFrom;
    private final LocalDate validTo;
    private UUID publishIdempotencyKey;
    private Instant publishedAt;
    private Instant revokedAt;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;
    private final List<DietItem> items;

    public DietPlan(
            UUID id,
            UUID studentId,
            UUID nutritionistId,
            String professionalRegistry,
            String title,
            String notes,
            DietPlanSource source,
            int versionNumber,
            DietPlanStatus status,
            LocalDate validFrom,
            LocalDate validTo,
            UUID publishIdempotencyKey,
            Instant publishedAt,
            Instant revokedAt,
            Instant createdAt,
            Instant updatedAt,
            long version,
            List<DietItem> items) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.nutritionistId = Objects.requireNonNull(nutritionistId, "nutritionistId is required");
        this.professionalRegistry =
                validateRequired(professionalRegistry, "Registro profissional (ex.: CRN)", 64);
        this.title = validateRequired(title, "Título do plano alimentar", 160);
        this.notes = normalizeOptional(notes, 1000);
        this.source = Objects.requireNonNull(source, "source is required");
        if (versionNumber < 1) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Versão do plano alimentar deve ser >= 1.");
        }
        this.versionNumber = versionNumber;
        this.status = Objects.requireNonNull(status, "status is required");
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom is required");
        if (validTo != null && validTo.isBefore(validFrom)) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Data final de vigência não pode ser anterior à data inicial.");
        }
        this.validTo = validTo;
        this.publishIdempotencyKey = publishIdempotencyKey;
        this.publishedAt = publishedAt;
        this.revokedAt = revokedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
        if (items == null || items.isEmpty()) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Plano alimentar deve conter ao menos um item.");
        }
        this.items = List.copyOf(items);
    }

    public static DietPlan createDraft(
            UUID studentId,
            UUID nutritionistId,
            String professionalRegistry,
            String title,
            String notes,
            int nextVersionNumber,
            LocalDate validFrom,
            LocalDate validTo,
            List<DietItem> items,
            Instant now) {
        return new DietPlan(
                UUID.randomUUID(),
                studentId,
                nutritionistId,
                professionalRegistry,
                title,
                notes,
                DietPlanSource.PROFESSIONAL_PRESCRIPTION,
                nextVersionNumber,
                DietPlanStatus.DRAFT,
                validFrom,
                validTo,
                null,
                null,
                null,
                now,
                now,
                0L,
                items);
    }

    public boolean publish(UUID idempotencyKey, Instant now) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        Objects.requireNonNull(now, "now is required");
        if (this.status == DietPlanStatus.PUBLISHED
                && idempotencyKey.equals(this.publishIdempotencyKey)) {
            return false;
        }
        if (this.status != DietPlanStatus.DRAFT) {
            throw new NutritionException(
                    ErrorCode.CONFLICT,
                    "Somente planos alimentares em rascunho (DRAFT) podem ser publicados.");
        }
        this.status = DietPlanStatus.PUBLISHED;
        this.publishIdempotencyKey = idempotencyKey;
        this.publishedAt = now;
        this.updatedAt = now;
        return true;
    }

    public boolean isActiveOn(LocalDate date) {
        if (status != DietPlanStatus.PUBLISHED) {
            return false;
        }
        if (date.isBefore(validFrom)) {
            return false;
        }
        return validTo == null || !date.isAfter(validTo);
    }

    private static String validateRequired(String raw, String label, int max) {
        if (raw == null || raw.isBlank()) {
            throw new NutritionException(ErrorCode.UNPROCESSABLE_ENTITY, label + " é obrigatório.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    label + " excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    private static String normalizeOptional(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new NutritionException(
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

    public UUID nutritionistId() {
        return nutritionistId;
    }

    public String professionalRegistry() {
        return professionalRegistry;
    }

    public String title() {
        return title;
    }

    public String notes() {
        return notes;
    }

    public DietPlanSource source() {
        return source;
    }

    public int versionNumber() {
        return versionNumber;
    }

    public DietPlanStatus status() {
        return status;
    }

    public LocalDate validFrom() {
        return validFrom;
    }

    public LocalDate validTo() {
        return validTo;
    }

    public UUID publishIdempotencyKey() {
        return publishIdempotencyKey;
    }

    public Instant publishedAt() {
        return publishedAt;
    }

    public Instant revokedAt() {
        return revokedAt;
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

    public List<DietItem> items() {
        return items;
    }
}
