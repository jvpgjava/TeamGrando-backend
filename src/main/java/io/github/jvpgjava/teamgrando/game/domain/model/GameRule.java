package io.github.jvpgjava.teamgrando.game.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.game.domain.exception.GameException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class GameRule {

    private final UUID id;
    private final GameEventType eventType;
    private final int versionNumber;
    private GameRuleStatus status;
    private final int xpDelta;
    private final int psDelta;
    private final int gcDelta;
    private final Integer dailyCap;
    private Instant activeFrom;
    private final String description;
    private UUID activateIdempotencyKey;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant activatedAt;

    public GameRule(
            UUID id,
            GameEventType eventType,
            int versionNumber,
            GameRuleStatus status,
            int xpDelta,
            int psDelta,
            int gcDelta,
            Integer dailyCap,
            Instant activeFrom,
            String description,
            UUID activateIdempotencyKey,
            UUID createdBy,
            Instant createdAt,
            Instant activatedAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.eventType = Objects.requireNonNull(eventType, "eventType is required");
        if (versionNumber < 1) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Versão da regra deve ser >= 1.");
        }
        this.versionNumber = versionNumber;
        this.status = Objects.requireNonNull(status, "status is required");
        if (xpDelta < 0 || psDelta < 0 || gcDelta < 0) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Deltas de XP, PS e GC devem ser inteiros não negativos.");
        }
        if (xpDelta == 0 && psDelta == 0 && gcDelta == 0) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Regra deve conceder ao menos um valor positivo de XP, PS ou GC.");
        }
        if (dailyCap != null && dailyCap < 1) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Limite diário (dailyCap) deve ser >= 1 quando informado.");
        }
        if (description == null || description.isBlank()) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Descrição da regra é obrigatória.");
        }
        String trimmedDesc = description.trim();
        if (trimmedDesc.length() > 300) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Descrição da regra excede o limite de 300 caracteres.");
        }
        this.xpDelta = xpDelta;
        this.psDelta = psDelta;
        this.gcDelta = gcDelta;
        this.dailyCap = dailyCap;
        this.activeFrom = activeFrom;
        this.description = trimmedDesc;
        this.activateIdempotencyKey = activateIdempotencyKey;
        this.createdBy = createdBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.activatedAt = activatedAt;
    }

    public static GameRule createDraft(
            GameEventType eventType,
            int nextVersionNumber,
            int xpDelta,
            int psDelta,
            int gcDelta,
            Integer dailyCap,
            String description,
            UUID createdBy,
            Instant now) {
        return new GameRule(
                UUID.randomUUID(),
                eventType,
                nextVersionNumber,
                GameRuleStatus.DRAFT,
                xpDelta,
                psDelta,
                gcDelta,
                dailyCap,
                null,
                description,
                null,
                createdBy,
                now,
                null);
    }

    public boolean activate(Instant activeFrom, UUID idempotencyKey, Instant now) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        if (this.status == GameRuleStatus.ACTIVE
                && idempotencyKey.equals(this.activateIdempotencyKey)) {
            return false;
        }
        if (this.status != GameRuleStatus.DRAFT) {
            throw new GameException(
                    ErrorCode.CONFLICT, "Somente regras em rascunho (DRAFT) podem ser ativadas.");
        }
        Instant effectiveFrom = activeFrom != null ? activeFrom : now;
        if (effectiveFrom.isBefore(now.minusSeconds(1))) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Regra não pode ser ativada retroativamente; activeFrom deve ser presente ou"
                            + " futuro.");
        }
        this.status = GameRuleStatus.ACTIVE;
        this.activeFrom = effectiveFrom;
        this.activateIdempotencyKey = idempotencyKey;
        this.activatedAt = now;
        return true;
    }

    public void supersede() {
        if (this.status == GameRuleStatus.ACTIVE) {
            this.status = GameRuleStatus.SUPERSEDED;
        }
    }

    public UUID id() {
        return id;
    }

    public GameEventType eventType() {
        return eventType;
    }

    public int versionNumber() {
        return versionNumber;
    }

    public GameRuleStatus status() {
        return status;
    }

    public int xpDelta() {
        return xpDelta;
    }

    public int psDelta() {
        return psDelta;
    }

    public int gcDelta() {
        return gcDelta;
    }

    public Integer dailyCap() {
        return dailyCap;
    }

    public Instant activeFrom() {
        return activeFrom;
    }

    public String description() {
        return description;
    }

    public UUID activateIdempotencyKey() {
        return activateIdempotencyKey;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant activatedAt() {
        return activatedAt;
    }
}
