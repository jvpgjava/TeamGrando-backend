package io.github.jvpgjava.teamgrando.season.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.season.application.port.in.SeasonUseCase;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonEconomyPort;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonParticipationRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonPeriodRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonScoreRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonSnapshotRepository;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import io.github.jvpgjava.teamgrando.season.domain.model.RankTier;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonParticipation;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonScore;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonSnapshot;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class SeasonService implements SeasonUseCase {

    private final SeasonPeriodRepository periodRepository;
    private final SeasonParticipationRepository participationRepository;
    private final SeasonScoreRepository scoreRepository;
    private final SeasonSnapshotRepository snapshotRepository;
    private final SeasonEconomyPort economyPort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public SeasonService(
            SeasonPeriodRepository periodRepository,
            SeasonParticipationRepository participationRepository,
            SeasonScoreRepository scoreRepository,
            SeasonSnapshotRepository snapshotRepository,
            SeasonEconomyPort economyPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.periodRepository = periodRepository;
        this.participationRepository = participationRepository;
        this.scoreRepository = scoreRepository;
        this.snapshotRepository = snapshotRepository;
        this.economyPort = economyPort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public List<SeasonPeriod> listSeasons() {
        return periodRepository.findAll();
    }

    @Override
    public List<SeasonPeriod> listAdminSeasons(Actor actor) {
        requireOwnerWithMfa(actor);
        return periodRepository.findAll();
    }

    @Override
    public SeasonPeriod createSeason(CreateSeasonCommand command) {
        requireOwnerWithMfa(command.actor());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            List<RankTier> tiers =
                    command.tiers() != null && !command.tiers().isEmpty()
                            ? command.tiers().stream()
                                    .map(t ->
                                            new RankTier(
                                                    UUID.randomUUID(),
                                                    t.ordinal(),
                                                    t.name(),
                                                    t.minScore(),
                                                    t.rewardGc()))
                                    .toList()
                            : RankTier.defaultThematicTiers();

            SeasonPeriod period =
                    SeasonPeriod.create(
                            command.code(),
                            command.title(),
                            command.startAt(),
                            command.endAt(),
                            command.timezone(),
                            command.reviewWindowHours(),
                            command.ruleVersion(),
                            command.rewardPolicy(),
                            tiers,
                            command.actor().actorId(),
                            now);

            if (periodRepository.existsByCode(period.code())) {
                throw new SeasonException(
                        ErrorCode.CONFLICT, "Já existe uma temporada com este código.");
            }
            if (periodRepository.existsOverlapping(period.startAt(), period.endAt(), null)) {
                throw new SeasonException(
                        ErrorCode.CONFLICT,
                        "Intervalo da temporada conflita com outra temporada existente.");
            }

            SeasonPeriod saved = periodRepository.insert(period);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "SEASON_CREATED",
                            "SEASON_PERIOD",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.code(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public SeasonPeriod updateSeason(UpdateSeasonCommand command) {
        requireOwnerWithMfa(command.actor());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            SeasonPeriod period =
                    periodRepository
                            .findById(command.seasonId())
                            .orElseThrow(() ->
                                    new SeasonException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Temporada não encontrada."));
            if (period.version() != command.expectedVersion()) {
                throw new SeasonException(
                        ErrorCode.STALE_VERSION,
                        "Versão da temporada desatualizada. Recarregue antes de salvar.");
            }
            List<RankTier> newTiers =
                    command.tiers() != null && !command.tiers().isEmpty()
                            ? command.tiers().stream()
                                    .map(t ->
                                            new RankTier(
                                                    UUID.randomUUID(),
                                                    t.ordinal(),
                                                    t.name(),
                                                    t.minScore(),
                                                    t.rewardGc()))
                                    .toList()
                            : null;

            period.updateScheduled(
                    command.title(),
                    command.startAt(),
                    command.endAt(),
                    command.timezone(),
                    command.reviewWindowHours(),
                    command.ruleVersion(),
                    command.rewardPolicy(),
                    newTiers,
                    command.status(),
                    now);

            if (periodRepository.existsOverlapping(period.startAt(), period.endAt(), period.id())) {
                throw new SeasonException(
                        ErrorCode.CONFLICT,
                        "Intervalo da temporada conflita com outra temporada existente.");
            }

            SeasonPeriod updated =
                    periodRepository.updateCheckingVersion(period, command.expectedVersion());
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "SEASON_UPDATED",
                            "SEASON_PERIOD",
                            updated.id().toString(),
                            AuditOutcome.SUCCESS,
                            "status=" + updated.status(),
                            command.traceId()));
            return updated;
        });
    }

    @Override
    public SeasonParticipation optIn(OptInCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            SeasonPeriod period =
                    periodRepository
                            .findById(command.seasonId())
                            .orElseThrow(() ->
                                    new SeasonException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Temporada não encontrada."));
            if (period.status() == SeasonStatus.CLOSED) {
                throw new SeasonException(
                        ErrorCode.CONFLICT,
                        "Não é possível alterar participação em temporada encerrada.");
            }
            Optional<SeasonParticipation> existing =
                    participationRepository.findBySeasonAndStudent(
                            period.id(), command.studentId());
            SeasonParticipation participation;
            if (existing.isPresent()) {
                participation = existing.get();
                participation.reOptIn(command.displayHandle(), now);
            } else {
                participation =
                        SeasonParticipation.optIn(
                                period.id(), command.studentId(), command.displayHandle(), now);
            }
            SeasonParticipation saved = participationRepository.upsert(participation);
            scoreRepository.ensureAndLock(period.id(), command.studentId(), now);
            return saved;
        });
    }

    @Override
    public void optOut(OptOutCommand command) {
        Instant now = timeProvider.now();
        transactionPort.executeInTransaction(() -> {
            SeasonPeriod period =
                    periodRepository
                            .findById(command.seasonId())
                            .orElseThrow(() ->
                                    new SeasonException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Temporada não encontrada."));
            if (period.status() == SeasonStatus.CLOSED) {
                throw new SeasonException(
                        ErrorCode.CONFLICT,
                        "Não é possível alterar participação em temporada encerrada.");
            }
            Optional<SeasonParticipation> existing =
                    participationRepository.findBySeasonAndStudent(
                            period.id(), command.studentId());
            if (existing.isPresent()) {
                SeasonParticipation p = existing.get();
                p.optOut(now);
                participationRepository.upsert(p);
            }
            return null;
        });
    }

    @Override
    public MySeasonStatusView getMySeasonStatus(UUID studentId, UUID seasonId) {
        SeasonPeriod period =
                periodRepository
                        .findById(seasonId)
                        .orElseThrow(() ->
                                new SeasonException(
                                        ErrorCode.RESOURCE_NOT_FOUND, "Temporada não encontrada."));

        if (period.status() == SeasonStatus.CLOSED) {
            Optional<SeasonSnapshot> snap =
                    snapshotRepository.findBySeasonAndStudent(seasonId, studentId);
            if (snap.isPresent()) {
                SeasonSnapshot s = snap.get();
                NextTier next = findNextTier(period, s.points());
                return new MySeasonStatusView(
                        period,
                        true,
                        s.displayHandle(),
                        s.points(),
                        s.levelSnapshot(),
                        s.tierName(),
                        next.name(),
                        next.minScore(),
                        s.denseRank(),
                        s.rewardGcAwarded());
            }
        }

        Optional<SeasonParticipation> partOpt =
                participationRepository.findBySeasonAndStudent(seasonId, studentId);
        boolean optedIn = partOpt.map(SeasonParticipation::optedIn).orElse(false);
        String handle = partOpt.map(SeasonParticipation::displayHandle).orElse(null);
        long points =
                scoreRepository
                        .findBySeasonAndStudent(seasonId, studentId)
                        .map(SeasonScore::points)
                        .orElse(0L);
        RankTier tier = period.resolveTier(points);
        NextTier next = findNextTier(period, points);
        int level = economyPort.resolveStudentLevel(studentId);
        Integer denseRank =
                optedIn ? scoreRepository.countDistinctHigherScores(seasonId, points) + 1 : null;

        return new MySeasonStatusView(
                period,
                optedIn,
                handle,
                points,
                level,
                tier.name(),
                next.name(),
                next.minScore(),
                denseRank,
                null);
    }

    @Override
    public RankingPageResult getRanking(RankingQuery query) {
        SeasonPeriod period =
                periodRepository
                        .findById(query.seasonId())
                        .orElseThrow(() ->
                                new SeasonException(
                                        ErrorCode.RESOURCE_NOT_FOUND, "Temporada não encontrada."));
        int limit = normalizeLimit(query.limit());

        if (period.status() == SeasonStatus.CLOSED) {
            DecodedRankCursor cursor = decodeRankCursor(query.cursor());
            List<SeasonSnapshot> fetched =
                    snapshotRepository.findBySeasonPage(
                            period.id(),
                            cursor != null ? cursor.rank() : null,
                            cursor != null ? cursor.studentId() : null,
                            limit + 1);
            boolean hasMore = fetched.size() > limit;
            List<SeasonSnapshot> page = hasMore ? fetched.subList(0, limit) : fetched;
            List<RankingEntryView> items =
                    page.stream()
                            .map(s ->
                                    new RankingEntryView(
                                            s.denseRank(),
                                            s.studentId(),
                                            s.displayHandle(),
                                            s.levelSnapshot(),
                                            s.tierName(),
                                            s.points()))
                            .toList();
            String nextCursor =
                    hasMore
                            ? encodeRankCursor(
                                    page.getLast().denseRank(), page.getLast().studentId())
                            : null;
            return new RankingPageResult(
                    period.id(), period.status(), true, items, nextCursor, hasMore);
        }

        DecodedScoreCursor cursor = decodeScoreCursor(query.cursor());
        List<SeasonScoreRepository.RankedParticipantRow> fetched =
                scoreRepository.findOptedInRankingPage(
                        period.id(),
                        cursor != null ? cursor.points() : null,
                        cursor != null ? cursor.studentId() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<SeasonScoreRepository.RankedParticipantRow> page =
                hasMore ? fetched.subList(0, limit) : fetched;
        if (page.isEmpty()) {
            return new RankingPageResult(
                    period.id(), period.status(), false, List.of(), null, false);
        }

        Set<UUID> studentIds =
                page.stream()
                        .map(SeasonScoreRepository.RankedParticipantRow::studentId)
                        .collect(Collectors.toSet());
        Map<UUID, Integer> levels = economyPort.resolveStudentLevels(studentIds);

        List<RankingEntryView> items = new ArrayList<>(page.size());
        long prevPoints = page.getFirst().points();
        int currentRank = scoreRepository.countDistinctHigherScores(period.id(), prevPoints) + 1;
        for (int i = 0; i < page.size(); i++) {
            SeasonScoreRepository.RankedParticipantRow row = page.get(i);
            if (i > 0 && row.points() < prevPoints) {
                currentRank++;
                prevPoints = row.points();
            }
            items.add(
                    new RankingEntryView(
                            currentRank,
                            row.studentId(),
                            row.displayHandle(),
                            levels.getOrDefault(row.studentId(), 1),
                            period.resolveTier(row.points()).name(),
                            row.points()));
        }
        String nextCursor =
                hasMore
                        ? encodeScoreCursor(page.getLast().points(), page.getLast().studentId())
                        : null;
        return new RankingPageResult(
                period.id(), period.status(), false, List.copyOf(items), nextCursor, hasMore);
    }

    @Override
    public void applySeasonalPointsEvent(SeasonalPointsEventCommand command) {
        if (command.delta() == 0L || command.occurredAt() == null) {
            return;
        }
        Instant now = timeProvider.now();

        transactionPort.executeInTransaction(() -> {
            Optional<SeasonPeriod> seasonOpt =
                    periodRepository.findContainingOccurrence(command.occurredAt());
            if (seasonOpt.isEmpty()) {
                return null;
            }
            SeasonPeriod season = seasonOpt.get();
            if (!season.containsOccurrence(command.occurredAt())) {
                return null;
            }

            boolean postClose = season.status() == SeasonStatus.CLOSED;
            boolean inserted =
                    scoreRepository.recordScoreEventIfAbsent(
                            season.id(),
                            command.studentId(),
                            command.ledgerEntryId(),
                            command.delta(),
                            command.occurredAt(),
                            postClose,
                            now);
            if (!inserted) {
                return null;
            }

            if (postClose) {
                auditUseCase.record(
                        new RecordAuditUseCase.RecordAuditCommand(
                                command.studentId(),
                                "SEASON_POST_CLOSE_ADJUSTMENT",
                                "SEASON_PERIOD",
                                season.id().toString(),
                                AuditOutcome.SUCCESS,
                                "entry=" + command.ledgerEntryId() + ",delta=" + command.delta(),
                                command.traceId() != null ? command.traceId() : "season-event"));
                return null;
            }

            SeasonScore score =
                    scoreRepository.ensureAndLock(season.id(), command.studentId(), now);
            score.applyDelta(command.delta(), now);
            scoreRepository.update(score);
            return null;
        });
    }

    @Override
    public CloseSeasonResult closeSeason(CloseSeasonCommand command) {
        requireOwnerWithMfa(command.actor());
        if (command.idempotencyKey() == null) {
            throw new SeasonException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para encerrar temporada.");
        }
        return closeSeasonInternal(
                command.seasonId(),
                command.actor().actorId(),
                command.idempotencyKey(),
                command.forceBeforeReviewWindowEnd(),
                command.traceId());
    }

    @Override
    public int processScheduledLifecycleTransitions() {
        Instant now = timeProvider.now();
        int transitions = 0;
        List<SeasonPeriod> all = periodRepository.findAll();
        for (SeasonPeriod candidate : all) {
            if (candidate.status() == SeasonStatus.CLOSED) {
                continue;
            }
            if ((candidate.status() == SeasonStatus.SCHEDULED
                            || candidate.status() == SeasonStatus.ACTIVE)
                    && candidate.advanceLifecycleIfDue(now)) {
                transactionPort.executeInTransaction(() -> {
                    SeasonPeriod locked =
                            periodRepository.findByIdForUpdate(candidate.id()).orElse(null);
                    if (locked != null && locked.advanceLifecycleIfDue(now)) {
                        periodRepository.updateLocked(locked);
                    }
                    return null;
                });
                transitions++;
            } else if (candidate.status() == SeasonStatus.CLOSING
                    && !now.isBefore(candidate.reviewWindowEndsAt())) {
                closeSeasonInternal(
                        candidate.id(),
                        null,
                        UUID.nameUUIDFromBytes(
                                ("auto-close:" + candidate.id()).getBytes(StandardCharsets.UTF_8)),
                        false,
                        "season-scheduler");
                transitions++;
            }
        }
        return transitions;
    }

    private CloseSeasonResult closeSeasonInternal(
            UUID seasonId,
            UUID actorId,
            UUID idempotencyKey,
            boolean forceBeforeReviewWindowEnd,
            String traceId) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            SeasonPeriod season =
                    periodRepository
                            .findByIdForUpdate(seasonId)
                            .orElseThrow(() ->
                                    new SeasonException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Temporada não encontrada."));

            boolean transitioned =
                    season.markClosed(idempotencyKey, now, forceBeforeReviewWindowEnd);
            if (!transitioned) {
                long existingCount = snapshotRepository.countBySeason(season.id());
                return new CloseSeasonResult(season, existingCount, 0L, true);
            }

            List<SeasonScoreRepository.RankedParticipantRow> ordered =
                    scoreRepository.findAllOptedInOrdered(season.id());
            Set<UUID> studentIds =
                    ordered.stream()
                            .map(SeasonScoreRepository.RankedParticipantRow::studentId)
                            .collect(Collectors.toSet());
            Map<UUID, Integer> levels = economyPort.resolveStudentLevels(studentIds);

            boolean grantRewards =
                    season.rewardPolicy() == SeasonRewardPolicy.TOP_TIERS_GC
                            && economyPort.rewardsEnabled();

            List<SeasonSnapshot> snapshots = new ArrayList<>(ordered.size());
            long rewardsGranted = 0L;
            int currentRank = 0;
            long prevPoints = -1L;

            for (int i = 0; i < ordered.size(); i++) {
                SeasonScoreRepository.RankedParticipantRow row = ordered.get(i);
                if (i == 0 || row.points() < prevPoints) {
                    currentRank++;
                    prevPoints = row.points();
                }
                RankTier tier = season.resolveTier(row.points());
                long rewardGc = 0L;
                if (grantRewards && tier.rewardGc() > 0) {
                    boolean awarded =
                            economyPort.awardSeasonCloseGc(
                                    row.studentId(),
                                    season.id(),
                                    season.ruleVersion(),
                                    tier.rewardGc(),
                                    tier.name(),
                                    now,
                                    traceId);
                    if (awarded) {
                        rewardGc = tier.rewardGc();
                        rewardsGranted++;
                    }
                }
                snapshots.add(
                        new SeasonSnapshot(
                                UUID.randomUUID(),
                                season.id(),
                                row.studentId(),
                                row.displayHandle(),
                                currentRank,
                                row.points(),
                                tier.name(),
                                levels.getOrDefault(row.studentId(), 1),
                                rewardGc,
                                season.rewardPolicy(),
                                season.ruleVersion(),
                                now));

                outboxPublisher.publish(
                        new DomainEventEnvelope(
                                UUID.randomUUID(),
                                "SeasonClosed.v1",
                                1,
                                season.id(),
                                now,
                                traceId != null ? traceId : "season-close",
                                Map.of(
                                        "seasonId", season.id().toString(),
                                        "studentId", row.studentId().toString(),
                                        "denseRank", String.valueOf(currentRank),
                                        "tierName", tier.name())));
            }

            if (!snapshots.isEmpty()) {
                snapshotRepository.insertAll(snapshots);
            }
            SeasonPeriod updated = periodRepository.updateLocked(season);

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            actorId,
                            "SEASON_CLOSED",
                            "SEASON_PERIOD",
                            updated.id().toString(),
                            AuditOutcome.SUCCESS,
                            "snapshots=" + snapshots.size() + ",rewards=" + rewardsGranted,
                            traceId != null ? traceId : "season-close"));

            return new CloseSeasonResult(updated, snapshots.size(), rewardsGranted, false);
        });
    }

    private static NextTier findNextTier(SeasonPeriod period, long points) {
        for (RankTier tier : period.tiers()) {
            if (tier.minScore() > points) {
                return new NextTier(tier.name(), tier.minScore());
            }
        }
        return new NextTier(null, null);
    }

    private static void requireOwnerWithMfa(Actor actor) {
        if (actor == null || actor.roles() == null || !actor.roles().contains("OWNER")) {
            throw new SeasonException(
                    ErrorCode.FORBIDDEN,
                    "Gestão administrativa de temporadas restrita a OWNER autorizado.");
        }
        if (actor.mfaEnrollmentRequired()) {
            throw new SeasonException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para esta operação.");
        }
    }

    private static int normalizeLimit(int requested) {
        if (requested < 1) {
            return 20;
        }
        return Math.min(requested, 100);
    }

    private static String encodeScoreCursor(long points, UUID studentId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((points + "|" + studentId).getBytes(StandardCharsets.UTF_8));
    }

    private static DecodedScoreCursor decodeScoreCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new DecodedScoreCursor(Long.parseLong(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new SeasonException(ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private static String encodeRankCursor(int rank, UUID studentId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((rank + "|" + studentId).getBytes(StandardCharsets.UTF_8));
    }

    private static DecodedRankCursor decodeRankCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new DecodedRankCursor(Integer.parseInt(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new SeasonException(ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record NextTier(String name, Long minScore) {}

    private record DecodedScoreCursor(long points, UUID studentId) {}

    private record DecodedRankCursor(int rank, UUID studentId) {}
}
