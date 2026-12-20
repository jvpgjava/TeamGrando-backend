package io.github.jvpgjava.teamgrando.game.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.game.domain.exception.GameException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record GameLedgerEntry(
        UUID id,
        UUID studentId,
        GameAssetType assetType,
        long delta,
        String sourceType,
        String sourceId,
        UUID ruleId,
        int ruleVersion,
        UUID reversalOfEntryId,
        UUID actorAccountId,
        String reason,
        UUID idempotencyKey,
        LocalDate effectiveDate,
        Instant effectiveAt,
        Instant createdAt) {

    public GameLedgerEntry {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(studentId, "studentId is required");
        Objects.requireNonNull(assetType, "assetType is required");
        if (delta == 0L) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Lançamento no ledger não pode possuir delta zero.");
        }
        if (sourceType == null || sourceType.isBlank()) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "sourceType é obrigatório no ledger.");
        }
        if (sourceId == null || sourceId.isBlank()) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "sourceId é obrigatório no ledger.");
        }
        if (ruleVersion < 1) {
            throw new GameException(ErrorCode.UNPROCESSABLE_ENTITY, "ruleVersion deve ser >= 1.");
        }
        if (reason == null || reason.isBlank()) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Motivo do lançamento é obrigatório.");
        }
        reason = reason.trim();
        if (reason.length() > 500) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Motivo do lançamento excede o limite de 500 caracteres.");
        }
        Objects.requireNonNull(effectiveDate, "effectiveDate is required");
        Objects.requireNonNull(effectiveAt, "effectiveAt is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }

    public boolean isReversal() {
        return reversalOfEntryId != null;
    }
}
