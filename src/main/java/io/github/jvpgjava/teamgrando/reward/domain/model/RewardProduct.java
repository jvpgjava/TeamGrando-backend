package io.github.jvpgjava.teamgrando.reward.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.reward.domain.exception.RewardException;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public final class RewardProduct {

    private final UUID id;
    private final String code;
    private String title;
    private String description;
    private final RewardProductKind kind;
    private long priceGc;
    private int stockAvailable;
    private int stockReserved;
    private Integer perStudentLimit;
    private String policyVersion;
    private RewardProductStatus status;
    private Instant validFrom;
    private Instant validTo;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public RewardProduct(
            UUID id,
            String code,
            String title,
            String description,
            RewardProductKind kind,
            long priceGc,
            int stockAvailable,
            int stockReserved,
            Integer perStudentLimit,
            String policyVersion,
            RewardProductStatus status,
            Instant validFrom,
            Instant validTo,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.code = normalizeCode(code);
        this.title = validateRequired(title, "Título da recompensa", 160);
        this.description = validateRequired(description, "Descrição da recompensa", 1000);
        this.kind = Objects.requireNonNull(kind, "kind is required");
        if (priceGc <= 0) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Preço em Grando Coins deve ser inteiro positivo.");
        }
        this.priceGc = priceGc;
        if (stockAvailable < 0 || stockReserved < 0) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Estoque nunca pode ser negativo.");
        }
        this.stockAvailable = stockAvailable;
        this.stockReserved = stockReserved;
        if (perStudentLimit != null && perStudentLimit < 1) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Limite por aluno deve ser >= 1.");
        }
        this.perStudentLimit = perStudentLimit;
        this.policyVersion = validateRequired(policyVersion, "Versão da política", 32);
        this.status = Objects.requireNonNull(status, "status is required");
        validateValidity(validFrom, validTo);
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.createdBy = createdBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static RewardProduct create(
            String code,
            String title,
            String description,
            RewardProductKind kind,
            long priceGc,
            int initialStock,
            Integer perStudentLimit,
            String policyVersion,
            RewardProductStatus initialStatus,
            Instant validFrom,
            Instant validTo,
            UUID createdBy,
            Instant now) {
        return new RewardProduct(
                UUID.randomUUID(),
                code,
                title,
                description,
                kind,
                priceGc,
                initialStock,
                0,
                perStudentLimit,
                policyVersion,
                initialStatus != null ? initialStatus : RewardProductStatus.DRAFT,
                validFrom,
                validTo,
                createdBy,
                now,
                now,
                0L);
    }

    public int update(
            String newTitle,
            String newDescription,
            Long newPriceGc,
            Integer newStockAvailable,
            Integer newPerStudentLimit,
            boolean clearPerStudentLimit,
            String newPolicyVersion,
            RewardProductStatus newStatus,
            Instant newValidFrom,
            Instant newValidTo,
            Instant now) {
        String nextTitle =
                newTitle != null ? validateRequired(newTitle, "Título da recompensa", 160) : title;
        String nextDesc =
                newDescription != null
                        ? validateRequired(newDescription, "Descrição da recompensa", 1000)
                        : description;
        long nextPrice = newPriceGc != null ? newPriceGc : priceGc;
        if (nextPrice <= 0) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Preço em Grando Coins deve ser inteiro positivo.");
        }
        int nextStock = newStockAvailable != null ? newStockAvailable : stockAvailable;
        if (nextStock < 0) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Estoque disponível não pode ser negativo.");
        }
        Integer nextLimit =
                clearPerStudentLimit
                        ? null
                        : (newPerStudentLimit != null ? newPerStudentLimit : perStudentLimit);
        if (nextLimit != null && nextLimit < 1) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Limite por aluno deve ser >= 1.");
        }
        String nextPolicy =
                newPolicyVersion != null
                        ? validateRequired(newPolicyVersion, "Versão da política", 32)
                        : policyVersion;
        Instant nextFrom = newValidFrom != null ? newValidFrom : validFrom;
        Instant nextTo = newValidTo != null ? newValidTo : validTo;
        validateValidity(nextFrom, nextTo);

        int stockDelta = nextStock - this.stockAvailable;
        this.title = nextTitle;
        this.description = nextDesc;
        this.priceGc = nextPrice;
        this.stockAvailable = nextStock;
        this.perStudentLimit = nextLimit;
        this.policyVersion = nextPolicy;
        if (newStatus != null) {
            this.status = newStatus;
        }
        this.validFrom = nextFrom;
        this.validTo = nextTo;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
        return stockDelta;
    }

    public boolean isRedeemableAt(Instant now) {
        if (status != RewardProductStatus.ACTIVE) {
            return false;
        }
        if (validFrom != null && now.isBefore(validFrom)) {
            return false;
        }
        return validTo == null || !now.isAfter(validTo);
    }

    public void reserveStock(int quantity, Instant now) {
        if (quantity < 1) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Quantidade de resgate deve ser >= 1.");
        }
        if (stockAvailable < quantity) {
            throw new RewardException(
                    ErrorCode.CONFLICT, "Estoque insuficiente para reservar esta recompensa.");
        }
        this.stockAvailable -= quantity;
        this.stockReserved += quantity;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void releaseReservedStock(int quantity, Instant now) {
        if (quantity < 1 || stockReserved < quantity) {
            throw new RewardException(
                    ErrorCode.CONFLICT, "Estoque reservado insuficiente para liberação.");
        }
        this.stockReserved -= quantity;
        this.stockAvailable += quantity;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void consumeReservedStock(int quantity, Instant now) {
        if (quantity < 1 || stockReserved < quantity) {
            throw new RewardException(
                    ErrorCode.CONFLICT, "Estoque reservado insuficiente para baixa definitiva.");
        }
        this.stockReserved -= quantity;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    private static String normalizeCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Código do produto é obrigatório.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 64 || !normalized.matches("^[A-Z0-9_\\-]+$")) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Código do produto deve conter apenas A-Z, 0-9, '_' ou '-'.");
        }
        return normalized;
    }

    private static String validateRequired(String raw, String label, int max) {
        if (raw == null || raw.isBlank()) {
            throw new RewardException(ErrorCode.UNPROCESSABLE_ENTITY, label + " é obrigatório.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    label + " excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    private static void validateValidity(Instant from, Instant to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Data final de validade não pode ser anterior à data inicial.");
        }
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public RewardProductKind kind() {
        return kind;
    }

    public long priceGc() {
        return priceGc;
    }

    public int stockAvailable() {
        return stockAvailable;
    }

    public int stockReserved() {
        return stockReserved;
    }

    public Integer perStudentLimit() {
        return perStudentLimit;
    }

    public String policyVersion() {
        return policyVersion;
    }

    public RewardProductStatus status() {
        return status;
    }

    public Instant validFrom() {
        return validFrom;
    }

    public Instant validTo() {
        return validTo;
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
}
