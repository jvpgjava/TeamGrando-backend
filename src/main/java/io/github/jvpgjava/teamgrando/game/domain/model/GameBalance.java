package io.github.jvpgjava.teamgrando.game.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.game.domain.exception.GameException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class GameBalance {

    private final UUID studentId;
    private final GameAssetType assetType;
    private long available;
    private long reserved;
    private long debt;
    private Instant updatedAt;
    private long version;

    public GameBalance(
            UUID studentId,
            GameAssetType assetType,
            long available,
            long reserved,
            long debt,
            Instant updatedAt,
            long version) {
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.assetType = Objects.requireNonNull(assetType, "assetType is required");
        if (available < 0 || reserved < 0 || debt < 0) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Saldos disponível, reservado e devedor nunca podem ser negativos.");
        }
        this.available = available;
        this.reserved = reserved;
        this.debt = debt;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static GameBalance zero(UUID studentId, GameAssetType assetType, Instant now) {
        return new GameBalance(studentId, assetType, 0L, 0L, 0L, now, 0L);
    }

    public void credit(long positiveAmount, Instant now) {
        if (positiveAmount <= 0) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Valor de crédito deve ser positivo.");
        }
        long remaining = positiveAmount;
        if (this.debt > 0) {
            long offset = Math.min(this.debt, remaining);
            this.debt -= offset;
            remaining -= offset;
        }
        this.available += remaining;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void applyReversal(long positiveAmount, Instant now) {
        if (positiveAmount <= 0) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Valor de reversão deve ser positivo.");
        }
        if (this.available >= positiveAmount) {
            this.available -= positiveAmount;
        } else {
            long shortage = positiveAmount - this.available;
            this.available = 0L;
            if (this.assetType == GameAssetType.GC) {
                this.debt += shortage;
            }
        }
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public long netBalance() {
        return available + reserved - debt;
    }

    public UUID studentId() {
        return studentId;
    }

    public GameAssetType assetType() {
        return assetType;
    }

    public long available() {
        return available;
    }

    public long reserved() {
        return reserved;
    }

    public long debt() {
        return debt;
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
