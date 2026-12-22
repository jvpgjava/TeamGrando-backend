package io.github.jvpgjava.teamgrando.reward.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.reward.domain.exception.RewardException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class RewardRedemption {

    private final UUID id;
    private final UUID studentId;
    private final UUID productId;
    private final String productCodeSnapshot;
    private final String productTitleSnapshot;
    private final RewardProductKind productKindSnapshot;
    private final String policyVersionSnapshot;
    private final int quantity;
    private final long unitPriceGcSnapshot;
    private final long totalCostGcSnapshot;
    private RedemptionStatus status;
    private String decisionReason;
    private String fulfillmentRefMasked;
    private UUID decidedBy;
    private final UUID idempotencyKey;
    private UUID lastTransitionIdemKey;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant decidedAt;
    private Instant fulfilledAt;
    private long version;

    public RewardRedemption(
            UUID id,
            UUID studentId,
            UUID productId,
            String productCodeSnapshot,
            String productTitleSnapshot,
            RewardProductKind productKindSnapshot,
            String policyVersionSnapshot,
            int quantity,
            long unitPriceGcSnapshot,
            long totalCostGcSnapshot,
            RedemptionStatus status,
            String decisionReason,
            String fulfillmentRefMasked,
            UUID decidedBy,
            UUID idempotencyKey,
            UUID lastTransitionIdemKey,
            Instant createdAt,
            Instant updatedAt,
            Instant decidedAt,
            Instant fulfilledAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.productId = Objects.requireNonNull(productId, "productId is required");
        this.productCodeSnapshot = Objects.requireNonNull(productCodeSnapshot);
        this.productTitleSnapshot = Objects.requireNonNull(productTitleSnapshot);
        this.productKindSnapshot = Objects.requireNonNull(productKindSnapshot);
        this.policyVersionSnapshot = Objects.requireNonNull(policyVersionSnapshot);
        if (quantity < 1) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Quantidade de resgate deve ser >= 1.");
        }
        this.quantity = quantity;
        this.unitPriceGcSnapshot = unitPriceGcSnapshot;
        this.totalCostGcSnapshot = totalCostGcSnapshot;
        this.status = Objects.requireNonNull(status, "status is required");
        this.decisionReason = decisionReason;
        this.fulfillmentRefMasked = fulfillmentRefMasked;
        this.decidedBy = decidedBy;
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        this.lastTransitionIdemKey = lastTransitionIdemKey;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.decidedAt = decidedAt;
        this.fulfilledAt = fulfilledAt;
        this.version = version;
    }

    public static RewardRedemption createReserved(
            UUID studentId, RewardProduct product, int quantity, UUID idempotencyKey, Instant now) {
        if (quantity < 1) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Quantidade de resgate deve ser >= 1.");
        }
        long totalCost;
        try {
            totalCost = Math.multiplyExact(product.priceGc(), (long) quantity);
        } catch (ArithmeticException ex) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Custo total de resgate excede o limite.");
        }
        return new RewardRedemption(
                UUID.randomUUID(),
                studentId,
                product.id(),
                product.code(),
                product.title(),
                product.kind(),
                product.policyVersion(),
                quantity,
                product.priceGc(),
                totalCost,
                RedemptionStatus.RESERVED,
                null,
                null,
                null,
                idempotencyKey,
                null,
                now,
                now,
                null,
                null,
                0L);
    }

    public TransitionOutcome transition(
            RedemptionStatus targetStatus,
            String reason,
            String fulfillmentRef,
            UUID actorId,
            UUID transitionIdemKey,
            Instant now) {
        Objects.requireNonNull(targetStatus, "targetStatus is required");
        Objects.requireNonNull(transitionIdemKey, "transitionIdemKey is required");
        Objects.requireNonNull(now, "now is required");

        if (transitionIdemKey.equals(this.lastTransitionIdemKey) && this.status == targetStatus) {
            return TransitionOutcome.IDEMPOTENT_REPLAY;
        }
        if (this.status.isTerminal()) {
            throw new RewardException(
                    ErrorCode.CONFLICT,
                    "Resgate em estado terminal (" + this.status + ") não pode ser alterado.");
        }

        switch (targetStatus) {
            case APPROVED -> {
                if (this.status != RedemptionStatus.RESERVED) {
                    throw new RewardException(
                            ErrorCode.CONFLICT,
                            "Somente resgates reservados (RESERVED) podem ser aprovados.");
                }
                String validReason = normalizeOptional(reason, 500);
                this.status = RedemptionStatus.APPROVED;
                this.decisionReason = validReason;
                this.decidedBy = actorId;
                this.decidedAt = now;
                this.lastTransitionIdemKey = transitionIdemKey;
                this.updatedAt = now;
                return TransitionOutcome.APPROVED_ONLY;
            }
            case FULFILLED -> {
                if (this.status != RedemptionStatus.RESERVED
                        && this.status != RedemptionStatus.APPROVED) {
                    throw new RewardException(
                            ErrorCode.CONFLICT,
                            "Somente resgates RESERVED ou APPROVED podem ser concluídos.");
                }
                String validReason = normalizeOptional(reason, 500);
                String validRef = normalizeOptional(fulfillmentRef, 120);
                this.status = RedemptionStatus.FULFILLED;
                this.decisionReason = validReason;
                this.fulfillmentRefMasked = validRef;
                this.decidedBy = actorId;
                if (this.decidedAt == null) {
                    this.decidedAt = now;
                }
                this.fulfilledAt = now;
                this.lastTransitionIdemKey = transitionIdemKey;
                this.updatedAt = now;
                return TransitionOutcome.CONSUMED_FINAL;
            }
            case REJECTED, FAILED -> {
                String validReason = validateRequiredReason(reason);
                if (this.status != RedemptionStatus.RESERVED
                        && this.status != RedemptionStatus.APPROVED) {
                    throw new RewardException(
                            ErrorCode.CONFLICT,
                            "Transição inválida a partir do estado " + this.status + ".");
                }
                this.status = targetStatus;
                this.decisionReason = validReason;
                this.decidedBy = actorId;
                this.decidedAt = now;
                this.lastTransitionIdemKey = transitionIdemKey;
                this.updatedAt = now;
                return TransitionOutcome.RELEASED_RESERVATION;
            }
            case CANCELLED -> {
                if (this.status != RedemptionStatus.RESERVED
                        && this.status != RedemptionStatus.APPROVED) {
                    throw new RewardException(
                            ErrorCode.CONFLICT,
                            "Somente resgates em andamento podem ser cancelados.");
                }
                String validReason = normalizeOptional(reason, 500);
                this.status = RedemptionStatus.CANCELLED;
                this.decisionReason = validReason;
                this.decidedBy = actorId;
                this.decidedAt = now;
                this.lastTransitionIdemKey = transitionIdemKey;
                this.updatedAt = now;
                return TransitionOutcome.RELEASED_RESERVATION;
            }
            case RESERVED ->
                    throw new RewardException(
                            ErrorCode.UNPROCESSABLE_ENTITY,
                            "Não é possível retornar ao estado RESERVED.");
        }
        throw new RewardException(ErrorCode.CONFLICT, "Transição não suportada.");
    }

    private static String validateRequiredReason(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Motivo auditável é obrigatório para recusa ou falha de entrega.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 500) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Motivo excede o limite de 500 caracteres.");
        }
        return trimmed;
    }

    private static String normalizeOptional(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Texto excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    public enum TransitionOutcome {
        IDEMPOTENT_REPLAY,
        APPROVED_ONLY,
        CONSUMED_FINAL,
        RELEASED_RESERVATION
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public UUID productId() {
        return productId;
    }

    public String productCodeSnapshot() {
        return productCodeSnapshot;
    }

    public String productTitleSnapshot() {
        return productTitleSnapshot;
    }

    public RewardProductKind productKindSnapshot() {
        return productKindSnapshot;
    }

    public String policyVersionSnapshot() {
        return policyVersionSnapshot;
    }

    public int quantity() {
        return quantity;
    }

    public long unitPriceGcSnapshot() {
        return unitPriceGcSnapshot;
    }

    public long totalCostGcSnapshot() {
        return totalCostGcSnapshot;
    }

    public RedemptionStatus status() {
        return status;
    }

    public String decisionReason() {
        return decisionReason;
    }

    public String fulfillmentRefMasked() {
        return fulfillmentRefMasked;
    }

    public UUID decidedBy() {
        return decidedBy;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public UUID lastTransitionIdemKey() {
        return lastTransitionIdemKey;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant decidedAt() {
        return decidedAt;
    }

    public Instant fulfilledAt() {
        return fulfilledAt;
    }

    public long version() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
