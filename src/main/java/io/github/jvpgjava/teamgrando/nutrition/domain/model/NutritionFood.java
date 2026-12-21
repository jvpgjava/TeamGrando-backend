package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class NutritionFood {

    private final UUID id;
    private final String code;
    private final FoodSnapshot snapshot;
    private final UUID createdBy;
    private final Instant createdAt;
    private final Instant updatedAt;

    public NutritionFood(
            UUID id,
            String code,
            FoodSnapshot snapshot,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.code = code != null && !code.isBlank() ? code.trim() : null;
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot is required");
        this.createdBy = createdBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
    }

    public static NutritionFood createFromConfirmedScan(
            FoodSnapshot snapshot, UUID studentId, Instant now) {
        return new NutritionFood(UUID.randomUUID(), null, snapshot, studentId, now, now);
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public FoodSnapshot snapshot() {
        return snapshot;
    }

    public String name() {
        return snapshot.name();
    }

    public String brand() {
        return snapshot.brand();
    }

    public FoodSource source() {
        return snapshot.source();
    }

    public ServingUnit baseUnit() {
        return snapshot.baseUnit();
    }

    public BigDecimal baseAmount() {
        return snapshot.baseAmount();
    }

    public BigDecimal densityGPerMl() {
        return snapshot.densityGPerMl();
    }

    public NutrientValues baseNutrients() {
        return snapshot.baseNutrients();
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
}
