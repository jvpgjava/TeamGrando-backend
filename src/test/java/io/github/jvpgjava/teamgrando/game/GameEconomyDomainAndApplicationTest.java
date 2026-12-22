package io.github.jvpgjava.teamgrando.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.game.application.GameFeatureSettings;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.game.application.port.out.GameAccountRepository;
import io.github.jvpgjava.teamgrando.game.application.port.out.GameBalanceRepository;
import io.github.jvpgjava.teamgrando.game.application.port.out.GameLedgerRepository;
import io.github.jvpgjava.teamgrando.game.application.port.out.GameRuleRepository;
import io.github.jvpgjava.teamgrando.game.application.port.out.StudentTimezonePort;
import io.github.jvpgjava.teamgrando.game.application.usecase.GameEconomyService;
import io.github.jvpgjava.teamgrando.game.domain.exception.GameException;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAccount;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameBalance;
import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameLedgerEntry;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRule;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRuleStatus;
import io.github.jvpgjava.teamgrando.game.domain.model.LevelPolicy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GameEconomyDomainAndApplicationTest {

    @ParameterizedTest
    @CsvSource({
        "-10, 1", "0, 1", "99, 1", "100, 2", "399, 2", "400, 3", "899, 3", "900, 4", "1600, 5",
        "2500, 6"
    })
    void levelPolicyMatchesApprovedQuadraticFormula(long netXp, int expectedLevel) {
        assertThat(LevelPolicy.levelForNetXp(netXp)).isEqualTo(expectedLevel);
    }

    @Test
    void domainBalanceDebtRuleActivationAndLedgerValidation() {
        Instant now = Instant.parse("2026-12-19T23:30:00Z");
        UUID studentId = UUID.randomUUID();

        // GC reversal beyond available records non-negative available=0 and separate debt
        GameBalance gc = GameBalance.zero(studentId, GameAssetType.GC, now);
        gc.credit(10, now);
        gc.applyReversal(15, now);
        assertThat(gc.available()).isZero();
        assertThat(gc.debt()).isEqualTo(5L);
        assertThat(gc.netBalance()).isEqualTo(-5L);

        // Next credit offsets debt first before increasing available
        gc.credit(8, now);
        assertThat(gc.debt()).isZero();
        assertThat(gc.available()).isEqualTo(3L);

        // XP reversal floors at 0 without debt
        GameBalance xp = GameBalance.zero(studentId, GameAssetType.XP, now);
        xp.credit(50, now);
        xp.applyReversal(80, now);
        assertThat(xp.available()).isZero();
        assertThat(xp.debt()).isZero();

        // Invalid rules rejected
        assertThatThrownBy(() ->
                        GameRule.createDraft(
                                GameEventType.WORKOUT_COMPLETED,
                                2,
                                0,
                                0,
                                0,
                                1,
                                "Zero deltas",
                                studentId,
                                now))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        GameRule.createDraft(
                                GameEventType.WORKOUT_COMPLETED,
                                2,
                                -10,
                                0,
                                0,
                                1,
                                "Negative",
                                studentId,
                                now))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        GameRule draft =
                GameRule.createDraft(
                        GameEventType.WORKOUT_COMPLETED,
                        2,
                        60,
                        12,
                        3,
                        1,
                        "Nova regra",
                        studentId,
                        now);
        // Retroactive activation rejected
        assertThatThrownBy(() -> draft.activate(now.minusSeconds(3600), UUID.randomUUID(), now))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        UUID key = UUID.randomUUID();
        assertThat(draft.activate(now.plusSeconds(60), key, now)).isTrue();
        assertThat(draft.activate(now.plusSeconds(60), key, now)).isFalse();
        assertThatThrownBy(() -> draft.activate(now.plusSeconds(60), UUID.randomUUID(), now))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void serviceHandlesIdempotencyCapsTimezonesLevelBonusNoFarmingReversalsAndReconciliation() {
        AtomicReference<Instant> clockRef =
                new AtomicReference<>(Instant.parse("2026-12-19T12:00:00Z"));
        TimeProvider clock = clockRef::get;
        TransactionPort tx =
                new TransactionPort() {
                    @Override
                    public <T> T executeInTransaction(Supplier<T> action) {
                        return action.get();
                    }
                };

        InMemoryAccountRepo accountRepo = new InMemoryAccountRepo();
        InMemoryBalanceRepo balanceRepo = new InMemoryBalanceRepo();
        InMemoryRuleRepo ruleRepo = new InMemoryRuleRepo();
        InMemoryLedgerRepo ledgerRepo = new InMemoryLedgerRepo();
        List<DomainEventEnvelope> events = new ArrayList<>();
        OutboxPublisherPort outbox = events::add;
        RecordAuditUseCase audit = cmd -> {};

        // Seed v1 rules (WORKOUT_COMPLETED=50 XP / 10 PS / 2 GC cap=1/day; COURSE_COMPLETED=100 XP
        // / 5 GC; LEVEL_UP=5 GC)
        Instant seedTs = Instant.parse("2026-01-01T00:00:00Z");
        ruleRepo.insert(
                new GameRule(
                        UUID.randomUUID(),
                        GameEventType.WORKOUT_COMPLETED,
                        1,
                        GameRuleStatus.ACTIVE,
                        50,
                        10,
                        2,
                        1,
                        seedTs,
                        "Treino concluído",
                        null,
                        null,
                        seedTs,
                        seedTs));
        ruleRepo.insert(
                new GameRule(
                        UUID.randomUUID(),
                        GameEventType.COURSE_COMPLETED,
                        1,
                        GameRuleStatus.ACTIVE,
                        100,
                        20,
                        5,
                        null,
                        seedTs,
                        "Curso concluído",
                        null,
                        null,
                        seedTs,
                        seedTs));
        ruleRepo.insert(
                new GameRule(
                        UUID.randomUUID(),
                        GameEventType.LEVEL_UP,
                        1,
                        GameRuleStatus.ACTIVE,
                        0,
                        0,
                        5,
                        null,
                        seedTs,
                        "Bônus de novo nível",
                        null,
                        null,
                        seedTs,
                        seedTs));

        StudentTimezonePort tzPort = id -> ZoneId.of("America/Sao_Paulo");
        GameEconomyService service =
                new GameEconomyService(
                        accountRepo,
                        balanceRepo,
                        ruleRepo,
                        ledgerRepo,
                        tzPort,
                        outbox,
                        audit,
                        tx,
                        clock,
                        new GameFeatureSettings(false, false));

        UUID student = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        GameEconomyUseCase.AdminActor ownerActor =
                new GameEconomyUseCase.AdminActor(owner, Set.of("OWNER"), false);

        // 1. Replay of same event sourceId does NOT duplicate XP/GC
        Instant day1 = Instant.parse("2026-12-10T15:00:00Z");
        GameEconomyUseCase.AwardResult r1 =
                service.awardForEvent(
                        new GameEconomyUseCase.AwardEventCommand(
                                student, GameEventType.WORKOUT_COMPLETED, "sess-1", day1, "t-1"));
        GameEconomyUseCase.AwardResult r1Replay =
                service.awardForEvent(
                        new GameEconomyUseCase.AwardEventCommand(
                                student, GameEventType.WORKOUT_COMPLETED, "sess-1", day1, "t-2"));
        assertThat(r1.applied()).isTrue();
        assertThat(r1Replay.applied()).isFalse();
        assertThat(r1Replay.skippedReason()).isEqualTo("ALREADY_AWARDED");

        // 2. Second workout on SAME local day (America/Sao_Paulo) blocked by daily_cap=1
        GameEconomyUseCase.AwardResult sameDayCap =
                service.awardForEvent(
                        new GameEconomyUseCase.AwardEventCommand(
                                student,
                                GameEventType.WORKOUT_COMPLETED,
                                "sess-2",
                                Instant.parse("2026-12-10T23:30:00Z"), // 20:30 BRT = still Dec 10!
                                "t-3"));
        assertThat(sameDayCap.applied()).isFalse();
        assertThat(sameDayCap.skippedReason()).isEqualTo("DAILY_CAP_REACHED");

        // 3. Award 4 courses (400 XP) + 1 workout (50 XP) => 450 XP => Level 3 (bonus for L2 and L3
        // = 2 x 5 GC = 10 GC)
        for (int i = 1; i <= 4; i++) {
            service.awardForEvent(
                    new GameEconomyUseCase.AwardEventCommand(
                            student,
                            GameEventType.COURSE_COMPLETED,
                            "course-" + i,
                            day1,
                            "t-c" + i));
        }
        GameEconomyUseCase.WalletView walletBeforeRev = service.getMyWallet(student);
        assertThat(walletBeforeRev.xp()).isEqualTo(450L);
        assertThat(walletBeforeRev.level()).isEqualTo(3);
        assertThat(walletBeforeRev.highestLevelAchieved()).isEqualTo(3);
        // GC = 2 (workout) + 20 (4 courses x 5) + 10 (level 2 + level 3 bonuses) = 32 GC
        assertThat(walletBeforeRev.availableGc()).isEqualTo(32L);
        assertThat(walletBeforeRev.rewardsEnabled()).isFalse();
        assertThat(walletBeforeRev.cashPrizesEnabled()).isFalse();

        // 4. Reverse 100 XP from course-4 -> XP drops to 350 -> Level drops to 2, highest stays 3!
        GameLedgerEntry course4Xp =
                ledgerRepo.all().stream()
                        .filter(e ->
                                "course-4".equals(e.sourceId())
                                        && e.assetType() == GameAssetType.XP)
                        .findFirst()
                        .orElseThrow();

        // Non-owner or owner without MFA blocked
        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        new GameEconomyUseCase.AdminActor(
                                                student, Set.of("STUDENT"), false),
                                        course4Xp.id(),
                                        50,
                                        "Fraude",
                                        UUID.randomUUID(),
                                        "t-deny")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        new GameEconomyUseCase.AdminActor(
                                                owner, Set.of("OWNER"), true),
                                        course4Xp.id(),
                                        50,
                                        "Fraude",
                                        UUID.randomUUID(),
                                        "t-mfa")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        // Reversal exceeding original amount rejected with 422
        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        ownerActor,
                                        course4Xp.id(),
                                        101,
                                        "Acima do original",
                                        UUID.randomUUID(),
                                        "t-over")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        UUID revKey = UUID.randomUUID();
        GameEconomyUseCase.ReversalResult rev =
                service.createReversal(
                        new GameEconomyUseCase.CreateReversalCommand(
                                ownerActor,
                                course4Xp.id(),
                                100,
                                "Correção auditada",
                                revKey,
                                "t-rev"));
        assertThat(rev.previousLevel()).isEqualTo(3);
        assertThat(rev.currentLevel()).isEqualTo(2);
        assertThat(events).anyMatch(e -> "LedgerReversed.v1".equals(e.type()));

        // Replay of reversal idempotent
        GameEconomyUseCase.ReversalResult revReplay =
                service.createReversal(
                        new GameEconomyUseCase.CreateReversalCommand(
                                ownerActor,
                                course4Xp.id(),
                                100,
                                "Correção auditada",
                                revKey,
                                "t-rev-2"));
        assertThat(revReplay.reversalEntry().id()).isEqualTo(rev.reversalEntry().id());

        // 5. Student earns 100 XP again (course-5) -> returns to Level 3 WITHOUT duplicate Level 3
        // GC bonus!
        GameEconomyUseCase.AwardResult recovered =
                service.awardForEvent(
                        new GameEconomyUseCase.AwardEventCommand(
                                student, GameEventType.COURSE_COMPLETED, "course-5", day1, "t-c5"));
        assertThat(recovered.currentLevel()).isEqualTo(3);
        assertThat(recovered.levelUpBonusesAwarded()).isZero();
        assertThat(service.getMyWallet(student).availableGc())
                .isEqualTo(37L); // 32 + 5 (course-5 only!)

        // 6. Reconciliation confirms projected balances == ledger sums
        GameEconomyUseCase.ReconciliationReport report = service.reconcileBalances(student);
        assertThat(report.balanced()).isTrue();
        assertThat(report.xpProjected()).isEqualTo(450L);
        assertThat(report.gcProjectedNet()).isEqualTo(37L);

        // 7. Create & activate future rule v2
        GameRule ruleV2 =
                service.createRule(
                        new GameEconomyUseCase.CreateRuleCommand(
                                ownerActor,
                                GameEventType.WORKOUT_COMPLETED,
                                60,
                                15,
                                3,
                                1,
                                "Regra v2 futura",
                                "t-r2"));
        assertThat(ruleV2.versionNumber()).isEqualTo(2);
        GameRule activatedV2 =
                service.activateRule(
                        new GameEconomyUseCase.ActivateRuleCommand(
                                ownerActor,
                                ruleV2.id(),
                                clock.now().plusSeconds(3600),
                                UUID.randomUUID(),
                                "t-r2-act"));
        assertThat(activatedV2.status()).isEqualTo(GameRuleStatus.ACTIVE);

        // Levels catalog
        GameEconomyUseCase.LevelsCatalogView levels = service.getLevelsCatalog();
        assertThat(levels.levels().get(2).level()).isEqualTo(3);
        assertThat(levels.levels().get(2).minXp()).isEqualTo(400L);

        // Ledger pagination (cursor roundtrip + invalid cursor + limit normalization)
        GameEconomyUseCase.LedgerPageResult page1 =
                service.getMyLedger(new GameEconomyUseCase.ListLedgerQuery(student, null, null, 2));
        assertThat(page1.hasMore()).isTrue();
        assertThat(page1.nextCursor()).isNotBlank();
        GameEconomyUseCase.LedgerPageResult page2 =
                service.getMyLedger(
                        new GameEconomyUseCase.ListLedgerQuery(
                                student, GameAssetType.XP, page1.nextCursor(), 0));
        assertThat(page2.items()).isNotEmpty();

        assertThatThrownBy(() ->
                        service.getMyLedger(
                                new GameEconomyUseCase.ListLedgerQuery(
                                        student, null, "bad-cursor", 10)))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        // Admin rules listing, activation & reversal guardrails
        assertThat(service.listRules(ownerActor)).isNotEmpty();
        assertThatThrownBy(() ->
                        service.activateRule(
                                new GameEconomyUseCase.ActivateRuleCommand(
                                        ownerActor, ruleV2.id(), null, null, "t-null-key")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() ->
                        service.activateRule(
                                new GameEconomyUseCase.ActivateRuleCommand(
                                        ownerActor,
                                        UUID.randomUUID(),
                                        null,
                                        UUID.randomUUID(),
                                        "t-missing-rule")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        ownerActor, course4Xp.id(), 10, "ok", null, "t-r-null")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        ownerActor,
                                        course4Xp.id(),
                                        0,
                                        "ok",
                                        UUID.randomUUID(),
                                        "t-r-zero")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        ownerActor,
                                        course4Xp.id(),
                                        10,
                                        "   ",
                                        UUID.randomUUID(),
                                        "t-r-blank")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        ownerActor,
                                        UUID.randomUUID(),
                                        10,
                                        "missing",
                                        UUID.randomUUID(),
                                        "t-r-missing")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertThatThrownBy(() ->
                        service.createReversal(
                                new GameEconomyUseCase.CreateReversalCommand(
                                        ownerActor,
                                        rev.reversalEntry().id(),
                                        10,
                                        "cannot reverse reversal",
                                        UUID.randomUUID(),
                                        "t-r-double")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Award edge cases: LEVEL_UP direct rejected, NO_ACTIVE_RULE, BEFORE_RULE_ACTIVE_FROM
        assertThatThrownBy(() ->
                        service.awardForEvent(
                                new GameEconomyUseCase.AwardEventCommand(
                                        student, GameEventType.LEVEL_UP, "manual", null, "t-lu")))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        GameEconomyUseCase.AwardResult noRule =
                service.awardForEvent(
                        new GameEconomyUseCase.AwardEventCommand(
                                student, GameEventType.HABIT_APPROVED, "h-1", null, "t-norule"));
        assertThat(noRule.applied()).isFalse();
        assertThat(noRule.skippedReason()).isEqualTo("NO_ACTIVE_RULE");

        GameEconomyUseCase.AwardResult beforeActive =
                service.awardForEvent(
                        new GameEconomyUseCase.AwardEventCommand(
                                student,
                                GameEventType.WORKOUT_COMPLETED,
                                "early-session",
                                clock.now().minusSeconds(60),
                                "t-early"));
        assertThat(beforeActive.applied()).isFalse();
        assertThat(beforeActive.skippedReason()).isEqualTo("BEFORE_RULE_ACTIVE_FROM");

        // Domain boundary guards on GameBalance, GameRule, GameLedgerEntry
        assertThatThrownBy(
                        () -> new GameBalance(student, GameAssetType.GC, -1, 0, 0, clock.now(), 0))
                .isInstanceOf(GameException.class);
        GameBalance b = GameBalance.zero(student, GameAssetType.GC, clock.now());
        assertThatThrownBy(() -> b.credit(0, clock.now())).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> b.applyReversal(0, clock.now())).isInstanceOf(GameException.class);

        assertThatThrownBy(() ->
                        GameRule.createDraft(
                                GameEventType.HABIT_APPROVED,
                                0,
                                10,
                                0,
                                0,
                                1,
                                "bad ver",
                                owner,
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        GameRule.createDraft(
                                GameEventType.HABIT_APPROVED,
                                1,
                                10,
                                0,
                                0,
                                0,
                                "bad cap",
                                owner,
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        GameRule.createDraft(
                                GameEventType.HABIT_APPROVED,
                                1,
                                10,
                                0,
                                0,
                                1,
                                " ",
                                owner,
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        new GameLedgerEntry(
                                UUID.randomUUID(),
                                student,
                                GameAssetType.XP,
                                0,
                                "SRC",
                                "id",
                                null,
                                1,
                                null,
                                null,
                                "reason",
                                null,
                                LocalDate.of(2026, 12, 19),
                                clock.now(),
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        new GameLedgerEntry(
                                UUID.randomUUID(),
                                student,
                                GameAssetType.XP,
                                10,
                                " ",
                                "id",
                                null,
                                1,
                                null,
                                null,
                                "reason",
                                null,
                                LocalDate.of(2026, 12, 19),
                                clock.now(),
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        new GameLedgerEntry(
                                UUID.randomUUID(),
                                student,
                                GameAssetType.XP,
                                10,
                                "SRC",
                                " ",
                                null,
                                1,
                                null,
                                null,
                                "reason",
                                null,
                                LocalDate.of(2026, 12, 19),
                                clock.now(),
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        new GameLedgerEntry(
                                UUID.randomUUID(),
                                student,
                                GameAssetType.XP,
                                10,
                                "SRC",
                                "id",
                                null,
                                0,
                                null,
                                null,
                                "reason",
                                null,
                                LocalDate.of(2026, 12, 19),
                                clock.now(),
                                clock.now()))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() ->
                        new GameLedgerEntry(
                                UUID.randomUUID(),
                                student,
                                GameAssetType.XP,
                                10,
                                "SRC",
                                "id",
                                null,
                                1,
                                null,
                                null,
                                " ",
                                null,
                                LocalDate.of(2026, 12, 19),
                                clock.now(),
                                clock.now()))
                .isInstanceOf(GameException.class);
    }

    @Test
    void reverseAwardsBySourceReversesAllPositiveEntriesIdempotently() {
        InMemoryAccountRepo accountRepo = new InMemoryAccountRepo();
        InMemoryBalanceRepo balanceRepo = new InMemoryBalanceRepo();
        InMemoryRuleRepo ruleRepo = new InMemoryRuleRepo();
        InMemoryLedgerRepo ledgerRepo = new InMemoryLedgerRepo();
        Instant now = Instant.parse("2026-12-19T12:00:00Z");
        ruleRepo.insert(
                new GameRule(
                        UUID.randomUUID(),
                        GameEventType.HABIT_APPROVED,
                        1,
                        GameRuleStatus.ACTIVE,
                        25,
                        10,
                        5,
                        10,
                        now.minusSeconds(3600),
                        "Hábito aprovado",
                        null,
                        null,
                        now,
                        now));
        GameEconomyService service =
                new GameEconomyService(
                        accountRepo,
                        balanceRepo,
                        ruleRepo,
                        ledgerRepo,
                        id -> ZoneId.of("America/Sao_Paulo"),
                        event -> {},
                        cmd -> {},
                        Supplier::get,
                        () -> now,
                        new GameFeatureSettings(false, false));

        UUID student = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        String checkinId = UUID.randomUUID().toString();

        service.awardForEvent(
                new GameEconomyUseCase.AwardEventCommand(
                        student, GameEventType.HABIT_APPROVED, checkinId, now, "t-hab"));
        assertThat(service.getMyWallet(student).xp()).isEqualTo(25L);
        assertThat(service.getMyWallet(student).availableGc()).isEqualTo(5L);

        UUID revIdem = UUID.randomUUID();
        int reversed =
                service.reverseAwardsBySource(
                        new GameEconomyUseCase.ReverseBySourceCommand(
                                student,
                                GameEventType.HABIT_APPROVED.name(),
                                checkinId,
                                reviewer,
                                "Revogação de evidência",
                                revIdem,
                                "t-rev-src"));
        assertThat(reversed).isEqualTo(3);
        assertThat(service.getMyWallet(student).xp()).isZero();
        assertThat(service.getMyWallet(student).availableGc()).isZero();
        assertThat(service.reconcileBalances(student).balanced()).isTrue();

        // Idempotent replay produces 0 additional reversals
        int replay =
                service.reverseAwardsBySource(
                        new GameEconomyUseCase.ReverseBySourceCommand(
                                student,
                                GameEventType.HABIT_APPROVED.name(),
                                checkinId,
                                reviewer,
                                "Revogação de evidência",
                                revIdem,
                                "t-rev-src-2"));
        assertThat(replay).isZero();

        // Season close GC: disabled when rewardsEnabled=false
        UUID seasonId = UUID.randomUUID();
        assertThat(
                        service.awardSeasonCloseGc(
                                new GameEconomyUseCase.AwardSeasonCloseGcCommand(
                                        student,
                                        seasonId,
                                        1,
                                        25L,
                                        "Lenda Grando",
                                        now,
                                        "t-sc-off")))
                .isFalse();

        // Enabled when rewardsEnabled=true, idempotent on replay
        GameEconomyService rewardsOnService =
                new GameEconomyService(
                        accountRepo,
                        balanceRepo,
                        ruleRepo,
                        ledgerRepo,
                        id -> ZoneId.of("America/Sao_Paulo"),
                        event -> {},
                        cmd -> {},
                        Supplier::get,
                        () -> now,
                        new GameFeatureSettings(true, false));
        assertThat(
                        rewardsOnService.awardSeasonCloseGc(
                                new GameEconomyUseCase.AwardSeasonCloseGcCommand(
                                        student,
                                        seasonId,
                                        1,
                                        0L,
                                        "Peso de Papel",
                                        now,
                                        "t-sc-zero")))
                .isFalse();
        assertThat(
                        rewardsOnService.awardSeasonCloseGc(
                                new GameEconomyUseCase.AwardSeasonCloseGcCommand(
                                        student, seasonId, 1, 25L, "Lenda Grando", now, "t-sc-1")))
                .isTrue();
        assertThat(
                        rewardsOnService.awardSeasonCloseGc(
                                new GameEconomyUseCase.AwardSeasonCloseGcCommand(
                                        student,
                                        seasonId,
                                        1,
                                        25L,
                                        "Lenda Grando",
                                        now,
                                        "t-sc-dup")))
                .isFalse();
        assertThat(rewardsOnService.getMyWallet(student).availableGc()).isEqualTo(25L);

        // GC reserve, release, consume & post-spend reversal keeping reconciliation balanced
        UUID redemption1 = UUID.randomUUID();
        rewardsOnService.reserveGc(student, 10L);
        assertThat(rewardsOnService.getMyWallet(student).availableGc()).isEqualTo(15L);
        assertThat(rewardsOnService.getMyWallet(student).reservedGc()).isEqualTo(10L);
        assertThat(rewardsOnService.reconcileBalances(student).balanced()).isTrue();

        rewardsOnService.releaseReservedGc(student, 10L);
        assertThat(rewardsOnService.getMyWallet(student).availableGc()).isEqualTo(25L);
        assertThat(rewardsOnService.getMyWallet(student).reservedGc()).isZero();

        rewardsOnService.reserveGc(student, 25L);
        rewardsOnService.consumeReservedGc(student, 25L, redemption1, "Resgate", "t-cons-1");
        // Replay is idempotent
        rewardsOnService.consumeReservedGc(student, 25L, redemption1, " ", "t-cons-2");
        assertThat(rewardsOnService.getMyWallet(student).availableGc()).isZero();
        assertThat(rewardsOnService.getMyWallet(student).reservedGc()).isZero();
        assertThat(rewardsOnService.reconcileBalances(student).balanced()).isTrue();

        // Guardrails on GameBalance reserve/release/consume
        GameBalance gb = GameBalance.zero(student, GameAssetType.GC, now);
        assertThatThrownBy(() -> gb.reserve(0L, now)).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> gb.reserve(5L, now))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() -> gb.releaseReserved(0L, now)).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> gb.releaseReserved(5L, now)).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> gb.consumeReserved(0L, now)).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> gb.consumeReserved(5L, now)).isInstanceOf(GameException.class);
        gb.applyReversal(5L, now);
        assertThat(gb.debt()).isEqualTo(5L);
        assertThatThrownBy(() -> gb.reserve(1L, now))
                .isInstanceOf(GameException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
    }

    private static final class InMemoryAccountRepo implements GameAccountRepository {
        private final Map<UUID, GameAccount> store = new HashMap<>();

        @Override
        public Optional<GameAccount> findByStudentId(UUID studentId) {
            return Optional.ofNullable(store.get(studentId));
        }

        @Override
        public GameAccount ensureAndLock(UUID studentId, Instant now) {
            return store.computeIfAbsent(studentId, id -> GameAccount.initialize(id, now));
        }

        @Override
        public GameAccount update(GameAccount account) {
            account.setVersion(account.version() + 1);
            store.put(account.studentId(), account);
            return account;
        }
    }

    private static final class InMemoryBalanceRepo implements GameBalanceRepository {
        private final Map<String, GameBalance> store = new HashMap<>();

        @Override
        public Map<GameAssetType, GameBalance> findByStudentId(UUID studentId) {
            Map<GameAssetType, GameBalance> map = new EnumMap<>(GameAssetType.class);
            for (GameBalance b : store.values()) {
                if (b.studentId().equals(studentId)) {
                    map.put(b.assetType(), b);
                }
            }
            return map;
        }

        @Override
        public GameBalance findOrCreate(UUID studentId, GameAssetType assetType, Instant now) {
            return store.computeIfAbsent(
                    studentId + ":" + assetType,
                    ignored -> GameBalance.zero(studentId, assetType, now));
        }

        @Override
        public GameBalance save(GameBalance balance) {
            balance.setVersion(balance.version() + 1);
            store.put(balance.studentId() + ":" + balance.assetType(), balance);
            return balance;
        }
    }

    private static final class InMemoryRuleRepo implements GameRuleRepository {
        private final Map<UUID, GameRule> store = new HashMap<>();

        @Override
        public List<GameRule> findAll() {
            return List.copyOf(store.values());
        }

        @Override
        public Optional<GameRule> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<GameRule> findActiveByEventType(GameEventType eventType) {
            return store.values().stream()
                    .filter(r -> r.eventType() == eventType && r.status() == GameRuleStatus.ACTIVE)
                    .findFirst();
        }

        @Override
        public int findMaxVersionNumber(GameEventType eventType) {
            return store.values().stream()
                    .filter(r -> r.eventType() == eventType)
                    .mapToInt(GameRule::versionNumber)
                    .max()
                    .orElse(0);
        }

        @Override
        public GameRule insert(GameRule rule) {
            store.put(rule.id(), rule);
            return rule;
        }

        @Override
        public GameRule update(GameRule rule) {
            store.put(rule.id(), rule);
            return rule;
        }
    }

    private static final class InMemoryLedgerRepo implements GameLedgerRepository {
        private final List<GameLedgerEntry> entries = new ArrayList<>();

        List<GameLedgerEntry> all() {
            return entries;
        }

        @Override
        public Optional<GameLedgerEntry> findById(UUID id) {
            return entries.stream().filter(e -> e.id().equals(id)).findFirst();
        }

        @Override
        public List<GameLedgerEntry> findOriginalAwardsBySource(
                UUID studentId, String sourceType, String sourceId) {
            return entries.stream()
                    .filter(e ->
                            !e.isReversal()
                                    && e.delta() > 0
                                    && e.studentId().equals(studentId)
                                    && e.sourceType().equals(sourceType)
                                    && e.sourceId().equals(sourceId))
                    .toList();
        }

        @Override
        public boolean existsAward(
                UUID studentId,
                GameAssetType assetType,
                String sourceType,
                String sourceId,
                int ruleVersion) {
            return entries.stream()
                    .anyMatch(e ->
                            !e.isReversal()
                                    && e.studentId().equals(studentId)
                                    && e.assetType() == assetType
                                    && e.sourceType().equals(sourceType)
                                    && e.sourceId().equals(sourceId)
                                    && e.ruleVersion() == ruleVersion);
        }

        @Override
        public long countDistinctAwardSourcesOnDate(
                UUID studentId, String sourceType, LocalDate effectiveDate) {
            return entries.stream()
                    .filter(e ->
                            !e.isReversal()
                                    && e.studentId().equals(studentId)
                                    && e.sourceType().equals(sourceType)
                                    && e.effectiveDate().equals(effectiveDate))
                    .map(GameLedgerEntry::sourceId)
                    .distinct()
                    .count();
        }

        @Override
        public Optional<GameLedgerEntry> findReversalBySourceAndIdempotencyKey(
                UUID sourceEntryId, UUID idempotencyKey) {
            return entries.stream()
                    .filter(e ->
                            sourceEntryId.equals(e.reversalOfEntryId())
                                    && idempotencyKey.equals(e.idempotencyKey()))
                    .findFirst();
        }

        @Override
        public long sumReversedPositiveAmount(UUID sourceEntryId) {
            return entries.stream()
                    .filter(e -> sourceEntryId.equals(e.reversalOfEntryId()))
                    .mapToLong(e -> -e.delta())
                    .sum();
        }

        @Override
        public Map<GameAssetType, Long> sumNetDeltaByAsset(UUID studentId) {
            Map<GameAssetType, Long> map = new EnumMap<>(GameAssetType.class);
            for (GameLedgerEntry e : entries) {
                if (e.studentId().equals(studentId)) {
                    map.merge(e.assetType(), e.delta(), Long::sum);
                }
            }
            return map;
        }

        @Override
        public List<GameLedgerEntry> findPage(
                UUID studentId,
                GameAssetType assetType,
                Instant cursorEffectiveAt,
                UUID cursorId,
                int limitPlusOne) {
            return entries.stream()
                    .filter(e -> e.studentId().equals(studentId))
                    .filter(e -> assetType == null || e.assetType() == assetType)
                    .sorted(
                            Comparator.comparing(GameLedgerEntry::effectiveAt)
                                    .reversed()
                                    .thenComparing(GameLedgerEntry::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public GameLedgerEntry insert(GameLedgerEntry entry) {
            entries.add(entry);
            return entry;
        }
    }
}
