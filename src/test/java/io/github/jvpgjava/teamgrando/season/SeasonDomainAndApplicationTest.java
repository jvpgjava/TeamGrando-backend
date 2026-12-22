package io.github.jvpgjava.teamgrando.season;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.season.application.port.in.SeasonUseCase;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonEconomyPort;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonParticipationRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonPeriodRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonScoreRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonSnapshotRepository;
import io.github.jvpgjava.teamgrando.season.application.usecase.SeasonService;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import io.github.jvpgjava.teamgrando.season.domain.model.RankTier;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonParticipation;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonScore;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonSnapshot;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SeasonDomainAndApplicationTest {

    private InMemoryPeriodRepo periodRepo;
    private InMemoryParticipationRepo participationRepo;
    private InMemoryScoreRepo scoreRepo;
    private InMemorySnapshotRepo snapshotRepo;
    private InMemoryEconomyPort economyPort;
    private List<DomainEventEnvelope> outbox;
    private List<RecordAuditUseCase.RecordAuditCommand> audits;
    private MutableClock clock;
    private SeasonService service;

    private UUID ownerId;
    private SeasonUseCase.Actor ownerActor;
    private SeasonUseCase.Actor ownerNoMfa;
    private SeasonUseCase.Actor studentActor;

    @BeforeEach
    void setUp() {
        periodRepo = new InMemoryPeriodRepo();
        participationRepo = new InMemoryParticipationRepo();
        scoreRepo = new InMemoryScoreRepo();
        snapshotRepo = new InMemorySnapshotRepo();
        economyPort = new InMemoryEconomyPort();
        outbox = new ArrayList<>();
        audits = new ArrayList<>();
        clock = new MutableClock(Instant.parse("2026-12-01T00:00:00Z"));
        service =
                new SeasonService(
                        periodRepo,
                        participationRepo,
                        scoreRepo,
                        snapshotRepo,
                        economyPort,
                        outbox::add,
                        audits::add,
                        Supplier::get,
                        clock);

        ownerId = UUID.randomUUID();
        ownerActor = new SeasonUseCase.Actor(ownerId, Set.of("OWNER"), false);
        ownerNoMfa = new SeasonUseCase.Actor(ownerId, Set.of("OWNER"), true);
        studentActor = new SeasonUseCase.Actor(UUID.randomUUID(), Set.of("STUDENT"), false);
    }

    @Test
    void domainWindowBoundaryHalfOpenTiersImmutabilityAndHandleSanitization() {
        Instant start = Instant.parse("2026-12-10T00:00:00Z");
        Instant end = Instant.parse("2027-01-10T00:00:00Z");
        SeasonPeriod season =
                SeasonPeriod.create(
                        "s2026-q4",
                        "Temporada Verão",
                        start,
                        end,
                        "America/Sao_Paulo",
                        48,
                        1,
                        SeasonRewardPolicy.NONE,
                        null,
                        ownerId,
                        clock.now());
        assertThat(season.code()).isEqualTo("S2026-Q4");
        assertThat(season.status()).isEqualTo(SeasonStatus.SCHEDULED);
        assertThat(season.tiers()).hasSize(7);
        assertThat(season.containsOccurrence(start.minusMillis(1))).isFalse();
        assertThat(season.containsOccurrence(start)).isTrue();
        assertThat(season.containsOccurrence(end.minusMillis(1))).isTrue();
        assertThat(season.containsOccurrence(end)).isFalse();
        assertThat(season.resolveTier(0L).name()).isEqualTo("Peso de Papel");
        assertThat(season.resolveTier(250L).name()).isEqualTo("Halter de Bronze");
        assertThat(season.resolveTier(1500L).name()).isEqualTo("Lenda Grando");

        // Invalid tiers/window/code/handle rejected
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "BAD CODE!",
                                "T",
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S2",
                                "T",
                                end,
                                start,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S2",
                                "T",
                                start,
                                end,
                                "Invalid/Zone",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S2",
                                "T",
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                List.of(new RankTier(UUID.randomUUID(), 1, "Alto", 50, 0)),
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);

        assertThatThrownBy(() ->
                        SeasonParticipation.optIn(
                                season.id(), UUID.randomUUID(), "user@email.com", clock.now()))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThat(
                        SeasonParticipation.optIn(season.id(), UUID.randomUUID(), null, clock.now())
                                .displayHandle())
                .startsWith("Atleta-");

        // Activate freezes rules
        season.updateScheduled(
                null, null, null, null, null, null, null, null, SeasonStatus.ACTIVE, clock.now());
        assertThat(season.status()).isEqualTo(SeasonStatus.ACTIVE);
        assertThatThrownBy(() ->
                        season.updateScheduled(
                                "Novo Título Proibido",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                clock.now()))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void fullSeasonLifecycleDenseRankTiesOptOutReversalsCloseIdempotencyAndScheduler() {
        Instant start = Instant.parse("2026-12-10T00:00:00Z");
        Instant end = Instant.parse("2026-12-20T00:00:00Z");

        // Auth guards
        assertThatThrownBy(() ->
                        service.createSeason(
                                new SeasonUseCase.CreateSeasonCommand(
                                        studentActor,
                                        "S1",
                                        "S1",
                                        start,
                                        end,
                                        "UTC",
                                        48,
                                        1,
                                        SeasonRewardPolicy.NONE,
                                        null,
                                        "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.createSeason(
                                new SeasonUseCase.CreateSeasonCommand(
                                        ownerNoMfa,
                                        "S1",
                                        "S1",
                                        start,
                                        end,
                                        "UTC",
                                        48,
                                        1,
                                        SeasonRewardPolicy.NONE,
                                        null,
                                        "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        // Create scheduled season with TOP_TIERS_GC reward policy (rewardsEnabled=true)
        economyPort.rewardsEnabled = true;
        List<SeasonUseCase.TierInput> tiers =
                List.of(
                        new SeasonUseCase.TierInput(1, "Peso de Papel", 0, 0),
                        new SeasonUseCase.TierInput(2, "Anilha de Ferro", 50, 10),
                        new SeasonUseCase.TierInput(3, "Halter de Bronze", 100, 25));
        SeasonPeriod season =
                service.createSeason(
                        new SeasonUseCase.CreateSeasonCommand(
                                ownerActor,
                                "S2026_12",
                                "Temporada Dezembro",
                                start,
                                end,
                                "America/Sao_Paulo",
                                48,
                                1,
                                SeasonRewardPolicy.TOP_TIERS_GC,
                                tiers,
                                "t-c1"));

        // Overlap rejected 409
        assertThatThrownBy(() ->
                        service.createSeason(
                                new SeasonUseCase.CreateSeasonCommand(
                                        ownerActor,
                                        "S2026_OVERLAP",
                                        "Overlap",
                                        start.plusSeconds(3600),
                                        end.plusSeconds(3600),
                                        "UTC",
                                        48,
                                        1,
                                        SeasonRewardPolicy.NONE,
                                        null,
                                        "t-ov")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Scheduler advances SCHEDULED -> ACTIVE at startAt
        clock.set(start);
        assertThat(service.processScheduledLifecycleTransitions()).isEqualTo(1);
        assertThat(periodRepo.findById(season.id()).orElseThrow().status())
                .isEqualTo(SeasonStatus.ACTIVE);

        // 4 students opt-in; 1 later opts-out
        UUID s1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID s2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID s3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID s4 = UUID.fromString("00000000-0000-0000-0000-000000000004");
        service.optIn(new SeasonUseCase.OptInCommand(s1, season.id(), "LoboAlpha", "t"));
        service.optIn(new SeasonUseCase.OptInCommand(s2, season.id(), "TigreBeta", "t"));
        service.optIn(new SeasonUseCase.OptInCommand(s3, season.id(), "AguiaGamma", "t"));
        service.optIn(new SeasonUseCase.OptInCommand(s4, season.id(), "OcultoDelta", "t"));
        service.optOut(new SeasonUseCase.OptOutCommand(s4, season.id(), "t"));

        // Boundary: event at exact startAt enters; event at exact endAt does NOT enter!
        UUID e1 = UUID.randomUUID();
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(s1, e1, 100L, start, "t-e1"));
        // Duplicate ledgerEntryId replay ignored
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(s1, e1, 100L, start, "t-e1-dup"));
        // Event at exact endAt excluded!
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        s1, UUID.randomUUID(), 500L, end, "t-end-excl"));

        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        s2, UUID.randomUUID(), 100L, start.plusSeconds(10), "t-e2"));
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        s3, UUID.randomUUID(), 60L, start.plusSeconds(20), "t-e3"));
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        s4, UUID.randomUUID(), 200L, start.plusSeconds(30), "t-e4"));

        // Dense ranking: s1 (100, rank 1), s2 (100, rank 1), s3 (60, rank 2); s4 (opted out)
        // HIDDEN!
        SeasonUseCase.RankingPageResult page1 =
                service.getRanking(new SeasonUseCase.RankingQuery(season.id(), null, 2));
        assertThat(page1.items()).hasSize(2);
        assertThat(page1.hasMore()).isTrue();
        assertThat(page1.items().get(0).denseRank()).isEqualTo(1);
        assertThat(page1.items().get(1).denseRank()).isEqualTo(1);
        assertThat(page1.items()).noneMatch(i -> i.studentId().equals(s4));

        SeasonUseCase.RankingPageResult page2 =
                service.getRanking(
                        new SeasonUseCase.RankingQuery(season.id(), page1.nextCursor(), 2));
        assertThat(page2.items()).hasSize(1);
        assertThat(page2.items().getFirst().studentId()).isEqualTo(s3);
        assertThat(page2.items().getFirst().denseRank()).isEqualTo(2);

        // Opted-out student still sees own neutral score/tier without public rank
        SeasonUseCase.MySeasonStatusView s4Status = service.getMySeasonStatus(s4, season.id());
        assertThat(s4Status.optedIn()).isFalse();
        assertThat(s4Status.points()).isEqualTo(200L);
        assertThat(s4Status.denseRank()).isNull();

        // Pre-close reversal recalculates score before closing (s2 drops 100 -> 70 -> rank 2)
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        s2, UUID.randomUUID(), -30L, start.plusSeconds(10), "t-rev-pre"));
        assertThat(service.getMySeasonStatus(s2, season.id()).points()).isEqualTo(70L);
        assertThat(service.getMySeasonStatus(s2, season.id()).denseRank()).isEqualTo(2);

        // Scheduler transitions ACTIVE -> CLOSING at endAt
        clock.set(end);
        assertThat(service.processScheduledLifecycleTransitions()).isEqualTo(1);
        assertThat(periodRepo.findById(season.id()).orElseThrow().status())
                .isEqualTo(SeasonStatus.CLOSING);

        // Attempting close during review window without force fails 409
        assertThatThrownBy(() ->
                        service.closeSeason(
                                new SeasonUseCase.CloseSeasonCommand(
                                        ownerActor,
                                        season.id(),
                                        UUID.randomUUID(),
                                        false,
                                        "t-early")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Advance past 48h review window -> scheduler closes automatically!
        clock.set(end.plusSeconds(48 * 3600L));
        assertThat(service.processScheduledLifecycleTransitions()).isEqualTo(1);
        assertThat(periodRepo.findById(season.id()).orElseThrow().status())
                .isEqualTo(SeasonStatus.CLOSED);
        assertThat(economyPort.awardedGc.get(s1)).isEqualTo(25L);
        assertThat(economyPort.awardedGc.get(s2)).isEqualTo(10L);
        assertThat(economyPort.awardedGc.get(s3)).isEqualTo(10L);
        assertThat(economyPort.awardedGc.containsKey(s4)).isFalse();

        // Repeated close does NOT duplicate rewards or snapshots
        SeasonUseCase.CloseSeasonResult replay =
                service.closeSeason(
                        new SeasonUseCase.CloseSeasonCommand(
                                ownerActor, season.id(), UUID.randomUUID(), false, "t-replay"));
        assertThat(replay.idempotentReplay()).isTrue();
        assertThat(replay.rewardsGrantedCount()).isZero();
        assertThat(economyPort.awardedGc.get(s1)).isEqualTo(25L);

        // Closed ranking serves frozen snapshots stably
        SeasonUseCase.RankingPageResult closedPage1 =
                service.getRanking(new SeasonUseCase.RankingQuery(season.id(), null, 2));
        assertThat(closedPage1.snapshotFrozen()).isTrue();
        assertThat(closedPage1.hasMore()).isTrue();
        SeasonUseCase.RankingPageResult closedPage2 =
                service.getRanking(
                        new SeasonUseCase.RankingQuery(season.id(), closedPage1.nextCursor(), 2));
        assertThat(closedPage2.items()).hasSize(1);

        // Post-close reversal records audited SEASON_POST_CLOSE_ADJUSTMENT without mutating
        // snapshot
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        s1, UUID.randomUUID(), -20L, start.plusSeconds(5), "t-rev-post"));
        assertThat(audits).anyMatch(a -> a.action().equals("SEASON_POST_CLOSE_ADJUSTMENT"));
        assertThat(service.getMySeasonStatus(s1, season.id()).points()).isEqualTo(100L);
    }

    @Test
    void edgeCasesUpdateScheduledInvalidTiersCursorsOptInOutClosedAndValidationGuards() {
        Instant start = Instant.parse("2026-12-10T00:00:00Z");
        Instant end = Instant.parse("2026-12-20T00:00:00Z");

        // RankTier validations
        assertThatThrownBy(() -> new RankTier(UUID.randomUUID(), 0, "A", 0, 0))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() -> new RankTier(UUID.randomUUID(), 1, " ", 0, 0))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() -> new RankTier(UUID.randomUUID(), 1, "a".repeat(81), 0, 0))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() -> new RankTier(UUID.randomUUID(), 1, "A", -1, 0))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() -> new RankTier(UUID.randomUUID(), 1, "A", 0, -1))
                .isInstanceOf(SeasonException.class);

        // SeasonPeriod validations (negative review, invalid ruleVersion, blank/long title/code,
        // dup tiers)
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_NEG_REV",
                                "Title",
                                start,
                                end,
                                "UTC",
                                -1,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_ZERO_RULE",
                                "Title",
                                start,
                                end,
                                "UTC",
                                48,
                                0,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                " ",
                                "Title",
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_BLANK_TITLE",
                                " ",
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_LONG_TITLE",
                                "t".repeat(161),
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_BLANK_TZ",
                                "Title",
                                start,
                                end,
                                " ",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_DUP_ORD",
                                "Title",
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                List.of(
                                        new RankTier(UUID.randomUUID(), 1, "A", 0, 0),
                                        new RankTier(UUID.randomUUID(), 1, "B", 10, 0)),
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonPeriod.create(
                                "S_DUP_MIN",
                                "Title",
                                start,
                                end,
                                "UTC",
                                48,
                                1,
                                SeasonRewardPolicy.NONE,
                                List.of(
                                        new RankTier(UUID.randomUUID(), 1, "A", 0, 0),
                                        new RankTier(UUID.randomUUID(), 2, "B", 0, 0)),
                                ownerId,
                                clock.now()))
                .isInstanceOf(SeasonException.class);

        // SeasonParticipation handle bounds & reOptIn
        UUID u1 = UUID.randomUUID();
        assertThatThrownBy(() -> SeasonParticipation.optIn(UUID.randomUUID(), u1, "A", clock.now()))
                .isInstanceOf(SeasonException.class);
        assertThatThrownBy(() ->
                        SeasonParticipation.optIn(
                                UUID.randomUUID(), u1, "a".repeat(49), clock.now()))
                .isInstanceOf(SeasonException.class);
        SeasonParticipation part =
                SeasonParticipation.optIn(UUID.randomUUID(), u1, "Handle1", clock.now());
        part.optOut(clock.now());
        part.reOptIn("Handle2", clock.now());
        assertThat(part.displayHandle()).isEqualTo("Handle2");
        assertThat(part.optedIn()).isTrue();
        part.reOptIn(null, clock.now());
        assertThat(part.displayHandle()).isEqualTo("Handle2");

        // Create scheduled season & update all mutable fields while SCHEDULED
        SeasonPeriod s1 =
                service.createSeason(
                        new SeasonUseCase.CreateSeasonCommand(
                                ownerActor,
                                "SCHED_1",
                                "Inicial",
                                start,
                                end,
                                "UTC",
                                24,
                                1,
                                SeasonRewardPolicy.NONE,
                                null,
                                "t-1"));
        assertThat(service.listSeasons()).hasSize(1);
        assertThat(service.listAdminSeasons(ownerActor)).hasSize(1);

        // Duplicate code rejected
        assertThatThrownBy(() ->
                        service.createSeason(
                                new SeasonUseCase.CreateSeasonCommand(
                                        ownerActor,
                                        "SCHED_1",
                                        "Dup",
                                        end.plusSeconds(10),
                                        end.plusSeconds(3600),
                                        "UTC",
                                        24,
                                        1,
                                        SeasonRewardPolicy.NONE,
                                        null,
                                        "t-dup")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Update not found & stale version
        assertThatThrownBy(() ->
                        service.updateSeason(
                                new SeasonUseCase.UpdateSeasonCommand(
                                        ownerActor,
                                        UUID.randomUUID(),
                                        "X",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        0L,
                                        "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertThatThrownBy(() ->
                        service.updateSeason(
                                new SeasonUseCase.UpdateSeasonCommand(
                                        ownerActor,
                                        s1.id(),
                                        "Stale",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        9L,
                                        "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.STALE_VERSION);

        // Valid scheduled update with new tiers, window, review window, rule version, rewardPolicy
        SeasonPeriod updated =
                service.updateSeason(
                        new SeasonUseCase.UpdateSeasonCommand(
                                ownerActor,
                                s1.id(),
                                "Atualizada",
                                start.plusSeconds(60),
                                end.plusSeconds(60),
                                "America/Sao_Paulo",
                                12,
                                2,
                                SeasonRewardPolicy.TOP_TIERS_GC,
                                List.of(
                                        new SeasonUseCase.TierInput(1, "Base", 0, 0),
                                        new SeasonUseCase.TierInput(2, "Pro", 100, 15)),
                                SeasonStatus.ACTIVE,
                                0L,
                                "t-upd"));
        assertThat(updated.status()).isEqualTo(SeasonStatus.ACTIVE);
        assertThat(updated.ruleVersion()).isEqualTo(2);

        // Transition ACTIVE -> CLOSING allowed; invalid transition CLOSING -> ACTIVE rejected
        SeasonPeriod closing =
                service.updateSeason(
                        new SeasonUseCase.UpdateSeasonCommand(
                                ownerActor,
                                s1.id(),
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                SeasonStatus.CLOSING,
                                1L,
                                "t-cls"));
        assertThat(closing.status()).isEqualTo(SeasonStatus.CLOSING);
        assertThatThrownBy(() ->
                        service.updateSeason(
                                new SeasonUseCase.UpdateSeasonCommand(
                                        ownerActor,
                                        s1.id(),
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        SeasonStatus.ACTIVE,
                                        2L,
                                        "t-bad-tr")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Empty ranking + invalid cursor + applySeasonalPointsEvent no-ops
        assertThat(service.getRanking(new SeasonUseCase.RankingQuery(s1.id(), null, 0)).items())
                .isEmpty();
        assertThatThrownBy(() ->
                        service.getRanking(
                                new SeasonUseCase.RankingQuery(s1.id(), "bad-cursor!", 10)))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        u1, UUID.randomUUID(), 0L, start.plusSeconds(120), "t-zero"));
        service.applySeasonalPointsEvent(
                new SeasonUseCase.SeasonalPointsEventCommand(
                        u1, UUID.randomUUID(), 10L, start.minusSeconds(3600), "t-out"));

        // Close missing key 400 -> force close -> optIn/optOut on CLOSED rejected 409 + invalid
        // closed cursor 400
        assertThatThrownBy(() ->
                        service.closeSeason(
                                new SeasonUseCase.CloseSeasonCommand(
                                        ownerActor, s1.id(), null, true, "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        service.closeSeason(
                new SeasonUseCase.CloseSeasonCommand(
                        ownerActor, s1.id(), UUID.randomUUID(), true, "t-fc"));
        assertThatThrownBy(
                        () -> service.optIn(new SeasonUseCase.OptInCommand(u1, s1.id(), "H", "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(() -> service.optOut(new SeasonUseCase.OptOutCommand(u1, s1.id(), "t")))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(() ->
                        service.getRanking(new SeasonUseCase.RankingQuery(s1.id(), "bad!", 10)))
                .isInstanceOf(SeasonException.class)
                .extracting(e -> ((SeasonException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    private static final class MutableClock implements TimeProvider {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void set(Instant next) {
            this.current = next;
        }

        @Override
        public Instant now() {
            return current;
        }
    }

    private static final class InMemoryPeriodRepo implements SeasonPeriodRepository {
        private final Map<UUID, SeasonPeriod> store = new HashMap<>();

        @Override
        public List<SeasonPeriod> findAll() {
            return store.values().stream()
                    .sorted(Comparator.comparing(SeasonPeriod::startAt).reversed())
                    .toList();
        }

        @Override
        public Optional<SeasonPeriod> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<SeasonPeriod> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public Optional<SeasonPeriod> findContainingOccurrence(Instant occurredAt) {
            return store.values().stream()
                    .filter(s -> s.containsOccurrence(occurredAt))
                    .findFirst();
        }

        @Override
        public boolean existsByCode(String code) {
            return store.values().stream().anyMatch(s -> s.code().equals(code));
        }

        @Override
        public boolean existsOverlapping(Instant startAt, Instant endAt, UUID excludeSeasonId) {
            return store.values().stream()
                    .filter(s -> excludeSeasonId == null || !s.id().equals(excludeSeasonId))
                    .anyMatch(s -> s.startAt().isBefore(endAt) && s.endAt().isAfter(startAt));
        }

        @Override
        public SeasonPeriod insert(SeasonPeriod period) {
            store.put(period.id(), period);
            return period;
        }

        @Override
        public SeasonPeriod updateCheckingVersion(SeasonPeriod period, long expectedVersion) {
            period.setVersion(expectedVersion + 1);
            store.put(period.id(), period);
            return period;
        }

        @Override
        public SeasonPeriod updateLocked(SeasonPeriod period) {
            period.setVersion(period.version() + 1);
            store.put(period.id(), period);
            return period;
        }
    }

    private static final class InMemoryParticipationRepo implements SeasonParticipationRepository {
        private final Map<String, SeasonParticipation> store = new HashMap<>();

        @Override
        public Optional<SeasonParticipation> findBySeasonAndStudent(UUID seasonId, UUID studentId) {
            return Optional.ofNullable(store.get(seasonId + ":" + studentId));
        }

        @Override
        public List<SeasonParticipation> findOptedInBySeason(UUID seasonId) {
            return store.values().stream()
                    .filter(p -> p.seasonId().equals(seasonId) && p.optedIn())
                    .toList();
        }

        @Override
        public SeasonParticipation upsert(SeasonParticipation p) {
            store.put(p.seasonId() + ":" + p.studentId(), p);
            return p;
        }
    }

    private final class InMemoryScoreRepo implements SeasonScoreRepository {
        private final Map<String, SeasonScore> scores = new HashMap<>();
        private final Set<String> seenEvents = new HashSet<>();

        @Override
        public Optional<SeasonScore> findBySeasonAndStudent(UUID seasonId, UUID studentId) {
            return Optional.ofNullable(scores.get(seasonId + ":" + studentId));
        }

        @Override
        public SeasonScore ensureAndLock(UUID seasonId, UUID studentId, Instant now) {
            return scores.computeIfAbsent(
                    seasonId + ":" + studentId, k -> SeasonScore.zero(seasonId, studentId, now));
        }

        @Override
        public SeasonScore update(SeasonScore score) {
            score.setVersion(score.version() + 1);
            scores.put(score.seasonId() + ":" + score.studentId(), score);
            return score;
        }

        @Override
        public boolean recordScoreEventIfAbsent(
                UUID seasonId,
                UUID studentId,
                UUID ledgerEntryId,
                long delta,
                Instant occurredAt,
                boolean postCloseAdjustment,
                Instant now) {
            return seenEvents.add(seasonId + ":" + ledgerEntryId);
        }

        @Override
        public List<RankedParticipantRow> findAllOptedInOrdered(UUID seasonId) {
            return participationRepo.findOptedInBySeason(seasonId).stream()
                    .map(p ->
                            new RankedParticipantRow(
                                    p.studentId(),
                                    p.displayHandle(),
                                    findBySeasonAndStudent(seasonId, p.studentId())
                                            .map(SeasonScore::points)
                                            .orElse(0L)))
                    .sorted(
                            Comparator.comparingLong(RankedParticipantRow::points)
                                    .reversed()
                                    .thenComparing(RankedParticipantRow::studentId))
                    .toList();
        }

        @Override
        public List<RankedParticipantRow> findOptedInRankingPage(
                UUID seasonId, Long cursorPoints, UUID cursorStudentId, int limitPlusOne) {
            return findAllOptedInOrdered(seasonId).stream()
                    .filter(r ->
                            cursorPoints == null
                                    || r.points() < cursorPoints
                                    || (r.points() == cursorPoints
                                            && r.studentId().compareTo(cursorStudentId) > 0))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public int countDistinctHigherScores(UUID seasonId, long points) {
            return (int)
                    findAllOptedInOrdered(seasonId).stream()
                            .map(RankedParticipantRow::points)
                            .filter(p -> p > points)
                            .distinct()
                            .count();
        }
    }

    private static final class InMemorySnapshotRepo implements SeasonSnapshotRepository {
        private final List<SeasonSnapshot> list = new ArrayList<>();

        @Override
        public Optional<SeasonSnapshot> findBySeasonAndStudent(UUID seasonId, UUID studentId) {
            return list.stream()
                    .filter(s -> s.seasonId().equals(seasonId) && s.studentId().equals(studentId))
                    .findFirst();
        }

        @Override
        public List<SeasonSnapshot> findBySeasonPage(
                UUID seasonId, Integer cursorRank, UUID cursorStudentId, int limitPlusOne) {
            return list.stream()
                    .filter(s -> s.seasonId().equals(seasonId))
                    .sorted(
                            Comparator.comparingInt(SeasonSnapshot::denseRank)
                                    .thenComparing(SeasonSnapshot::studentId))
                    .filter(s ->
                            cursorRank == null
                                    || s.denseRank() > cursorRank
                                    || (s.denseRank() == cursorRank
                                            && s.studentId().compareTo(cursorStudentId) > 0))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public long countBySeason(UUID seasonId) {
            return list.stream().filter(s -> s.seasonId().equals(seasonId)).count();
        }

        @Override
        public void insertAll(List<SeasonSnapshot> snapshots) {
            list.addAll(snapshots);
        }
    }

    private static final class InMemoryEconomyPort implements SeasonEconomyPort {
        boolean rewardsEnabled = false;
        final Map<UUID, Long> awardedGc = new HashMap<>();

        @Override
        public boolean rewardsEnabled() {
            return rewardsEnabled;
        }

        @Override
        public int resolveStudentLevel(UUID studentId) {
            return 2;
        }

        @Override
        public Map<UUID, Integer> resolveStudentLevels(Set<UUID> studentIds) {
            Map<UUID, Integer> map = new HashMap<>();
            studentIds.forEach(id -> map.put(id, 2));
            return map;
        }

        @Override
        public boolean awardSeasonCloseGc(
                UUID studentId,
                UUID seasonId,
                int ruleVersion,
                long gcAmount,
                String tierName,
                Instant closedAt,
                String traceId) {
            if (awardedGc.containsKey(studentId)) {
                return false;
            }
            awardedGc.put(studentId, gcAmount);
            return true;
        }
    }
}
