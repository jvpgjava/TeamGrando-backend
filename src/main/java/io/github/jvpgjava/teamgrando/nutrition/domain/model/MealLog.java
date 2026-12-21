package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

public final class MealLog {

    private final UUID id;
    private final UUID studentId;
    private LocalDate localDate;
    private final String timezone;
    private MealSlot mealSlot;
    private final UUID foodId;
    private final FoodSnapshot foodSnapshot;
    private BigDecimal consumedAmount;
    private ServingUnit consumedUnit;
    private NutrientValues calculatedNutrients;
    private String note;
    private final boolean voluntaryReflection;
    private Instant deletedAt;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public MealLog(
            UUID id,
            UUID studentId,
            LocalDate localDate,
            String timezone,
            MealSlot mealSlot,
            UUID foodId,
            FoodSnapshot foodSnapshot,
            BigDecimal consumedAmount,
            ServingUnit consumedUnit,
            NutrientValues calculatedNutrients,
            String note,
            boolean voluntaryReflection,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.localDate = Objects.requireNonNull(localDate, "localDate is required");
        this.timezone = validateTimezone(timezone);
        this.mealSlot = Objects.requireNonNull(mealSlot, "mealSlot is required");
        this.foodId = foodId;
        this.foodSnapshot = Objects.requireNonNull(foodSnapshot, "foodSnapshot is required");
        if (consumedAmount == null || consumedAmount.signum() <= 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Quantidade consumida deve ser maior que zero.");
        }
        this.consumedAmount = consumedAmount;
        this.consumedUnit = Objects.requireNonNull(consumedUnit, "consumedUnit is required");
        this.calculatedNutrients =
                Objects.requireNonNull(calculatedNutrients, "calculatedNutrients is required");
        this.note = normalizeOptional(note, 500);
        this.voluntaryReflection = voluntaryReflection;
        this.deletedAt = deletedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static MealLog create(
            UUID studentId,
            LocalDate localDate,
            String timezone,
            MealSlot mealSlot,
            UUID foodId,
            FoodSnapshot foodSnapshot,
            BigDecimal consumedAmount,
            ServingUnit consumedUnit,
            String note,
            boolean voluntaryReflection,
            Instant now) {
        String validTz = validateTimezone(timezone);
        LocalDate effectiveDate =
                localDate != null ? localDate : now.atZone(ZoneId.of(validTz)).toLocalDate();
        NutrientValues calculated = foodSnapshot.calculateForServing(consumedAmount, consumedUnit);
        return new MealLog(
                UUID.randomUUID(),
                studentId,
                effectiveDate,
                validTz,
                mealSlot != null ? mealSlot : MealSlot.OTHER,
                foodId,
                foodSnapshot,
                consumedAmount,
                consumedUnit,
                calculated,
                note,
                voluntaryReflection,
                null,
                now,
                now,
                0L);
    }

    public void update(
            LocalDate newDate,
            MealSlot newMealSlot,
            BigDecimal newAmount,
            ServingUnit newUnit,
            String newNote,
            boolean clearNote,
            Instant now) {
        if (this.deletedAt != null) {
            throw new NutritionException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Registro alimentar não encontrado.");
        }
        BigDecimal nextAmount = newAmount != null ? newAmount : this.consumedAmount;
        ServingUnit nextUnit = newUnit != null ? newUnit : this.consumedUnit;
        NutrientValues recalculated = foodSnapshot.calculateForServing(nextAmount, nextUnit);
        String nextNote =
                clearNote ? null : (newNote != null ? normalizeOptional(newNote, 500) : this.note);

        if (newDate != null) {
            this.localDate = newDate;
        }
        if (newMealSlot != null) {
            this.mealSlot = newMealSlot;
        }
        this.consumedAmount = nextAmount;
        this.consumedUnit = nextUnit;
        this.calculatedNutrients = recalculated;
        this.note = nextNote;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void markDeleted(Instant now) {
        this.deletedAt = Objects.requireNonNull(now, "now is required");
        this.updatedAt = now;
    }

    private static String validateTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA é obrigatório.");
        }
        String trimmed = timezone.trim();
        try {
            ZoneId.of(trimmed);
            return trimmed;
        } catch (DateTimeException ex) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA inválido: " + trimmed);
        }
    }

    private static String normalizeOptional(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Observação excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public LocalDate localDate() {
        return localDate;
    }

    public String timezone() {
        return timezone;
    }

    public MealSlot mealSlot() {
        return mealSlot;
    }

    public UUID foodId() {
        return foodId;
    }

    public FoodSnapshot foodSnapshot() {
        return foodSnapshot;
    }

    public BigDecimal consumedAmount() {
        return consumedAmount;
    }

    public ServingUnit consumedUnit() {
        return consumedUnit;
    }

    public NutrientValues calculatedNutrients() {
        return calculatedNutrients;
    }

    public String note() {
        return note;
    }

    public boolean voluntaryReflection() {
        return voluntaryReflection;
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
