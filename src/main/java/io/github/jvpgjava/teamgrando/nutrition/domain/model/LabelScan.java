package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class LabelScan {

    private final UUID id;
    private final UUID studentId;
    private final UUID assetId;
    private LabelScanStatus status;
    private final String providerName;
    private final String parsedFoodName;
    private final String parsedBrand;
    private final ServingUnit parsedBaseUnit;
    private final BigDecimal parsedBaseAmount;
    private final BigDecimal parsedDensityGPerMl;
    private final NutrientValues parsedNutrients;
    private final BigDecimal confidence;
    private UUID confirmedFoodId;
    private final UUID idempotencyKey;
    private UUID confirmIdempotencyKey;
    private final Instant createdAt;
    private Instant confirmedAt;
    private Instant updatedAt;

    public LabelScan(
            UUID id,
            UUID studentId,
            UUID assetId,
            LabelScanStatus status,
            String providerName,
            String parsedFoodName,
            String parsedBrand,
            ServingUnit parsedBaseUnit,
            BigDecimal parsedBaseAmount,
            BigDecimal parsedDensityGPerMl,
            NutrientValues parsedNutrients,
            BigDecimal confidence,
            UUID confirmedFoodId,
            UUID idempotencyKey,
            UUID confirmIdempotencyKey,
            Instant createdAt,
            Instant confirmedAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.assetId = assetId;
        this.status = Objects.requireNonNull(status, "status is required");
        this.providerName =
                providerName != null && !providerName.isBlank()
                        ? providerName.trim()
                        : "manual-fallback";
        this.parsedFoodName = parsedFoodName;
        this.parsedBrand = parsedBrand;
        this.parsedBaseUnit = parsedBaseUnit;
        this.parsedBaseAmount = parsedBaseAmount;
        this.parsedDensityGPerMl = parsedDensityGPerMl;
        this.parsedNutrients =
                parsedNutrients != null ? parsedNutrients : NutrientValues.ALL_UNKNOWN;
        if (confidence != null
                && (confidence.signum() < 0 || confidence.compareTo(BigDecimal.ONE) > 0)) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Confiança de leitura deve estar entre 0 e 1.");
        }
        this.confidence = confidence;
        this.confirmedFoodId = confirmedFoodId;
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        this.confirmIdempotencyKey = confirmIdempotencyKey;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.confirmedAt = confirmedAt;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
    }

    public boolean markConfirmed(UUID foodId, UUID confirmKey, Instant now) {
        Objects.requireNonNull(foodId, "foodId is required");
        Objects.requireNonNull(confirmKey, "confirmKey is required");
        Objects.requireNonNull(now, "now is required");
        if (this.status == LabelScanStatus.CONFIRMED
                && confirmKey.equals(this.confirmIdempotencyKey)) {
            return false;
        }
        if (this.status == LabelScanStatus.CONFIRMED || this.status == LabelScanStatus.DISCARDED) {
            throw new NutritionException(
                    ErrorCode.CONFLICT, "Este escaneamento de rótulo já foi finalizado.");
        }
        this.status = LabelScanStatus.CONFIRMED;
        this.confirmedFoodId = foodId;
        this.confirmIdempotencyKey = confirmKey;
        this.confirmedAt = now;
        this.updatedAt = now;
        return true;
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public UUID assetId() {
        return assetId;
    }

    public LabelScanStatus status() {
        return status;
    }

    public String providerName() {
        return providerName;
    }

    public String parsedFoodName() {
        return parsedFoodName;
    }

    public String parsedBrand() {
        return parsedBrand;
    }

    public ServingUnit parsedBaseUnit() {
        return parsedBaseUnit;
    }

    public BigDecimal parsedBaseAmount() {
        return parsedBaseAmount;
    }

    public BigDecimal parsedDensityGPerMl() {
        return parsedDensityGPerMl;
    }

    public NutrientValues parsedNutrients() {
        return parsedNutrients;
    }

    public BigDecimal confidence() {
        return confidence;
    }

    public UUID confirmedFoodId() {
        return confirmedFoodId;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public UUID confirmIdempotencyKey() {
        return confirmIdempotencyKey;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant confirmedAt() {
        return confirmedAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
