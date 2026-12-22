package io.github.jvpgjava.teamgrando.season.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class SeasonPeriod {

    private final UUID id;
    private final String code;
    private String title;
    private Instant startAt;
    private Instant endAt;
    private String timezone;
    private int reviewWindowHours;
    private int ruleVersion;
    private SeasonRewardPolicy rewardPolicy;
    private SeasonStatus status;
    private UUID closeIdempotencyKey;
    private Instant closingStartedAt;
    private Instant closedAt;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;
    private List<RankTier> tiers;

    public SeasonPeriod(
            UUID id,
            String code,
            String title,
            Instant startAt,
            Instant endAt,
            String timezone,
            int reviewWindowHours,
            int ruleVersion,
            SeasonRewardPolicy rewardPolicy,
            SeasonStatus status,
            UUID closeIdempotencyKey,
            Instant closingStartedAt,
            Instant closedAt,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version,
            List<RankTier> tiers) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.code = normalizeCode(code);
        this.title = normalizeTitle(title);
        validateWindow(startAt, endAt);
        this.startAt = startAt;
        this.endAt = endAt;
        this.timezone = validateTimezone(timezone);
        if (reviewWindowHours < 0) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Janela de revisão deve ser >= 0 horas.");
        }
        this.reviewWindowHours = reviewWindowHours;
        if (ruleVersion < 1) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Versão de regra da temporada deve ser >= 1.");
        }
        this.ruleVersion = ruleVersion;
        this.rewardPolicy = Objects.requireNonNull(rewardPolicy, "rewardPolicy is required");
        this.status = Objects.requireNonNull(status, "status is required");
        this.closeIdempotencyKey = closeIdempotencyKey;
        this.closingStartedAt = closingStartedAt;
        this.closedAt = closedAt;
        this.createdBy = createdBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
        this.tiers = validateAndSortTiers(tiers);
    }

    public static SeasonPeriod create(
            String code,
            String title,
            Instant startAt,
            Instant endAt,
            String timezone,
            int reviewWindowHours,
            int ruleVersion,
            SeasonRewardPolicy rewardPolicy,
            List<RankTier> tiers,
            UUID createdBy,
            Instant now) {
        List<RankTier> effectiveTiers =
                tiers == null || tiers.isEmpty() ? RankTier.defaultThematicTiers() : tiers;
        SeasonStatus initialStatus =
                !now.isBefore(startAt) && now.isBefore(endAt)
                        ? SeasonStatus.ACTIVE
                        : (now.isBefore(startAt) ? SeasonStatus.SCHEDULED : SeasonStatus.CLOSING);
        return new SeasonPeriod(
                UUID.randomUUID(),
                code,
                title,
                startAt,
                endAt,
                timezone,
                reviewWindowHours,
                ruleVersion,
                rewardPolicy != null ? rewardPolicy : SeasonRewardPolicy.NONE,
                initialStatus,
                null,
                initialStatus == SeasonStatus.CLOSING ? now : null,
                null,
                createdBy,
                now,
                now,
                0L,
                effectiveTiers);
    }

    public void updateScheduled(
            String newTitle,
            Instant newStartAt,
            Instant newEndAt,
            String newTimezone,
            Integer newReviewWindowHours,
            Integer newRuleVersion,
            SeasonRewardPolicy newRewardPolicy,
            List<RankTier> newTiers,
            SeasonStatus requestedStatus,
            Instant now) {
        boolean ruleChangeRequested =
                newTitle != null
                        || newStartAt != null
                        || newEndAt != null
                        || newTimezone != null
                        || newReviewWindowHours != null
                        || newRuleVersion != null
                        || newRewardPolicy != null
                        || (newTiers != null && !newTiers.isEmpty());

        if (this.status != SeasonStatus.SCHEDULED && ruleChangeRequested) {
            throw new SeasonException(
                    ErrorCode.CONFLICT,
                    "Temporada ativa, em fechamento ou encerrada possui regras, intervalo e elos"
                            + " congelados.");
        }

        if (ruleChangeRequested) {
            String nextTitle = newTitle != null ? normalizeTitle(newTitle) : this.title;
            Instant nextStart = newStartAt != null ? newStartAt : this.startAt;
            Instant nextEnd = newEndAt != null ? newEndAt : this.endAt;
            validateWindow(nextStart, nextEnd);
            String nextTz = newTimezone != null ? validateTimezone(newTimezone) : this.timezone;
            int nextReview =
                    newReviewWindowHours != null ? newReviewWindowHours : this.reviewWindowHours;
            if (nextReview < 0) {
                throw new SeasonException(
                        ErrorCode.UNPROCESSABLE_ENTITY, "Janela de revisão deve ser >= 0 horas.");
            }
            int nextRuleVer = newRuleVersion != null ? newRuleVersion : this.ruleVersion;
            if (nextRuleVer < 1) {
                throw new SeasonException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Versão de regra da temporada deve ser >= 1.");
            }
            List<RankTier> nextTiers =
                    newTiers != null && !newTiers.isEmpty()
                            ? validateAndSortTiers(newTiers)
                            : this.tiers;

            this.title = nextTitle;
            this.startAt = nextStart;
            this.endAt = nextEnd;
            this.timezone = nextTz;
            this.reviewWindowHours = nextReview;
            this.ruleVersion = nextRuleVer;
            if (newRewardPolicy != null) {
                this.rewardPolicy = newRewardPolicy;
            }
            this.tiers = nextTiers;
        }

        if (requestedStatus != null && requestedStatus != this.status) {
            if (this.status == SeasonStatus.SCHEDULED && requestedStatus == SeasonStatus.ACTIVE) {
                this.status = SeasonStatus.ACTIVE;
            } else if (this.status == SeasonStatus.ACTIVE
                    && requestedStatus == SeasonStatus.CLOSING) {
                this.status = SeasonStatus.CLOSING;
                this.closingStartedAt = now;
            } else {
                throw new SeasonException(
                        ErrorCode.CONFLICT,
                        "Transição de estado inválida para temporada: "
                                + this.status
                                + " -> "
                                + requestedStatus);
            }
        }
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public boolean containsOccurrence(Instant occurredAt) {
        Objects.requireNonNull(occurredAt, "occurredAt is required");
        return !occurredAt.isBefore(startAt) && occurredAt.isBefore(endAt);
    }

    public Instant reviewWindowEndsAt() {
        return endAt.plus(Duration.ofHours(reviewWindowHours));
    }

    public boolean advanceLifecycleIfDue(Instant now) {
        if (this.status == SeasonStatus.SCHEDULED
                && !now.isBefore(startAt)
                && now.isBefore(endAt)) {
            this.status = SeasonStatus.ACTIVE;
            this.updatedAt = now;
            return true;
        }
        if ((this.status == SeasonStatus.SCHEDULED || this.status == SeasonStatus.ACTIVE)
                && !now.isBefore(endAt)) {
            this.status = SeasonStatus.CLOSING;
            this.closingStartedAt = now;
            this.updatedAt = now;
            return true;
        }
        return false;
    }

    public boolean markClosed(
            UUID idempotencyKey, Instant now, boolean forceBeforeReviewWindowEnd) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        Objects.requireNonNull(now, "now is required");
        if (this.status == SeasonStatus.CLOSED) {
            return false;
        }
        if (!forceBeforeReviewWindowEnd && now.isBefore(reviewWindowEndsAt())) {
            throw new SeasonException(
                    ErrorCode.CONFLICT,
                    "Temporada ainda está dentro da janela de revisão até "
                            + reviewWindowEndsAt()
                            + ".");
        }
        this.status = SeasonStatus.CLOSED;
        this.closeIdempotencyKey = idempotencyKey;
        if (this.closingStartedAt == null) {
            this.closingStartedAt = now;
        }
        this.closedAt = now;
        this.updatedAt = now;
        return true;
    }

    public RankTier resolveTier(long points) {
        long safePoints = Math.max(0L, points);
        RankTier matched = tiers.getFirst();
        for (RankTier tier : tiers) {
            if (safePoints >= tier.minScore()) {
                matched = tier;
            } else {
                break;
            }
        }
        return matched;
    }

    private static List<RankTier> validateAndSortTiers(List<RankTier> raw) {
        if (raw == null || raw.isEmpty()) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Temporada deve definir ao menos um elo de classificação.");
        }
        List<RankTier> sorted =
                raw.stream().sorted(Comparator.comparingLong(RankTier::minScore)).toList();
        if (sorted.getFirst().minScore() != 0L) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "O primeiro elo da temporada deve iniciar em pontuação mínima 0.");
        }
        Set<Integer> ordinals = new HashSet<>();
        Set<Long> mins = new HashSet<>();
        for (RankTier t : sorted) {
            if (!ordinals.add(t.ordinal())) {
                throw new SeasonException(
                        ErrorCode.UNPROCESSABLE_ENTITY, "Ordem de elo duplicada: " + t.ordinal());
            }
            if (!mins.add(t.minScore())) {
                throw new SeasonException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Pontuação mínima de elo duplicada: " + t.minScore());
            }
        }
        return List.copyOf(sorted);
    }

    private static void validateWindow(Instant start, Instant end) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Intervalo da temporada deve satisfazer startAt < endAt.");
        }
    }

    private static String normalizeCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Código da temporada é obrigatório.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 64 || !normalized.matches("^[A-Z0-9_\\-]+$")) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Código da temporada deve conter apenas A-Z, 0-9, '_' ou '-'.");
        }
        return normalized;
    }

    private static String normalizeTitle(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Título da temporada é obrigatório.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 160) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Título da temporada excede o limite de 160 caracteres.");
        }
        return trimmed;
    }

    private static String validateTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA é obrigatório.");
        }
        String trimmed = timezone.trim();
        try {
            ZoneId.of(trimmed);
            return trimmed;
        } catch (DateTimeException ex) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Fuso horário IANA inválido: " + trimmed);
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

    public Instant startAt() {
        return startAt;
    }

    public Instant endAt() {
        return endAt;
    }

    public String timezone() {
        return timezone;
    }

    public int reviewWindowHours() {
        return reviewWindowHours;
    }

    public int ruleVersion() {
        return ruleVersion;
    }

    public SeasonRewardPolicy rewardPolicy() {
        return rewardPolicy;
    }

    public SeasonStatus status() {
        return status;
    }

    public UUID closeIdempotencyKey() {
        return closeIdempotencyKey;
    }

    public Instant closingStartedAt() {
        return closingStartedAt;
    }

    public Instant closedAt() {
        return closedAt;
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

    public List<RankTier> tiers() {
        return tiers;
    }
}
