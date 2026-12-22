package io.github.jvpgjava.teamgrando.game.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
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
import io.github.jvpgjava.teamgrando.game.domain.exception.GameException;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAccount;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameBalance;
import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameLedgerEntry;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRule;
import io.github.jvpgjava.teamgrando.game.domain.model.LevelPolicy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class GameEconomyService implements GameEconomyUseCase {

    private final GameAccountRepository accountRepository;
    private final GameBalanceRepository balanceRepository;
    private final GameRuleRepository ruleRepository;
    private final GameLedgerRepository ledgerRepository;
    private final StudentTimezonePort timezonePort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final GameFeatureSettings featureSettings;

    public GameEconomyService(
            GameAccountRepository accountRepository,
            GameBalanceRepository balanceRepository,
            GameRuleRepository ruleRepository,
            GameLedgerRepository ledgerRepository,
            StudentTimezonePort timezonePort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            GameFeatureSettings featureSettings) {
        this.accountRepository = accountRepository;
        this.balanceRepository = balanceRepository;
        this.ruleRepository = ruleRepository;
        this.ledgerRepository = ledgerRepository;
        this.timezonePort = timezonePort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.featureSettings = featureSettings;
    }

    @Override
    public WalletView getMyWallet(UUID studentId) {
        Instant now = timeProvider.now();
        GameAccount account =
                accountRepository
                        .findByStudentId(studentId)
                        .orElseGet(() -> GameAccount.initialize(studentId, now));
        Map<GameAssetType, GameBalance> balances = balanceRepository.findByStudentId(studentId);
        GameBalance xp =
                balances.getOrDefault(
                        GameAssetType.XP, GameBalance.zero(studentId, GameAssetType.XP, now));
        GameBalance gc =
                balances.getOrDefault(
                        GameAssetType.GC, GameBalance.zero(studentId, GameAssetType.GC, now));
        GameBalance ps =
                balances.getOrDefault(
                        GameAssetType.PS, GameBalance.zero(studentId, GameAssetType.PS, now));

        int currentLevel = LevelPolicy.levelForNetXp(xp.available());
        return new WalletView(
                studentId,
                xp.available(),
                currentLevel,
                Math.max(account.highestLevelAchieved(), currentLevel),
                LevelPolicy.minXpForLevel(currentLevel),
                LevelPolicy.minXpForLevel(currentLevel + 1),
                gc.available(),
                gc.reserved(),
                gc.debt(),
                ps.available(),
                featureSettings.rewardsEnabled(),
                featureSettings.cashPrizesEnabled());
    }

    @Override
    public LedgerPageResult getMyLedger(ListLedgerQuery query) {
        int limit = query.limit() < 1 ? 20 : Math.min(query.limit(), 100);
        DecodedCursor cursor = decodeCursor(query.cursor());
        List<GameLedgerEntry> fetched =
                ledgerRepository.findPage(
                        query.studentId(),
                        query.assetType(),
                        cursor != null ? cursor.effectiveAt() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<GameLedgerEntry> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore ? encodeCursor(page.getLast().effectiveAt(), page.getLast().id()) : null;
        return new LedgerPageResult(List.copyOf(page), nextCursor, hasMore);
    }

    @Override
    public LevelsCatalogView getLevelsCatalog() {
        int levelUpBonusGc =
                ruleRepository
                        .findActiveByEventType(GameEventType.LEVEL_UP)
                        .map(GameRule::gcDelta)
                        .orElse(0);
        return new LevelsCatalogView(
                LevelPolicy.POLICY_VERSION,
                levelUpBonusGc,
                featureSettings.rewardsEnabled(),
                featureSettings.cashPrizesEnabled(),
                LevelPolicy.thresholds(LevelPolicy.DEFAULT_DISPLAY_MAX_LEVEL, levelUpBonusGc));
    }

    @Override
    public List<GameRule> listRules(AdminActor actor) {
        requireOwnerWithMfa(actor);
        return ruleRepository.findAll();
    }

    @Override
    public GameRule createRule(CreateRuleCommand command) {
        requireOwnerWithMfa(command.actor());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            int nextVersion = ruleRepository.findMaxVersionNumber(command.eventType()) + 1;
            GameRule draft =
                    GameRule.createDraft(
                            command.eventType(),
                            nextVersion,
                            command.xpDelta(),
                            command.psDelta(),
                            command.gcDelta(),
                            command.dailyCap(),
                            command.description(),
                            command.actor().actorId(),
                            now);
            GameRule saved = ruleRepository.insert(draft);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "GAME_RULE_CREATED",
                            "GAME_RULE",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.eventType() + ":v" + saved.versionNumber(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public GameRule activateRule(ActivateRuleCommand command) {
        requireOwnerWithMfa(command.actor());
        if (command.idempotencyKey() == null) {
            throw new GameException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para ativar regra.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            GameRule rule =
                    ruleRepository
                            .findById(command.ruleId())
                            .orElseThrow(() ->
                                    new GameException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Regra de gamificação não encontrada."));
            boolean transitioned =
                    rule.activate(command.activeFrom(), command.idempotencyKey(), now);
            if (!transitioned) {
                return rule;
            }
            Optional<GameRule> currentActive =
                    ruleRepository.findActiveByEventType(rule.eventType());
            if (currentActive.isPresent() && !currentActive.get().id().equals(rule.id())) {
                GameRule old = currentActive.get();
                old.supersede();
                ruleRepository.update(old);
            }
            GameRule saved = ruleRepository.update(rule);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "GAME_RULE_ACTIVATED",
                            "GAME_RULE",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.eventType() + ":v" + saved.versionNumber(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public ReversalResult createReversal(CreateReversalCommand command) {
        requireOwnerWithMfa(command.actor());
        if (command.idempotencyKey() == null) {
            throw new GameException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para registrar reversão.");
        }
        if (command.amount() <= 0) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Valor da reversão deve ser inteiro positivo.");
        }
        if (command.reason() == null || command.reason().isBlank()) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Motivo auditável da reversão é obrigatório.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            GameLedgerEntry original =
                    ledgerRepository
                            .findById(command.sourceEntryId())
                            .orElseThrow(() ->
                                    new GameException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Lançamento original não encontrado no ledger."));
            if (original.isReversal() || original.delta() <= 0) {
                throw new GameException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Somente lançamentos positivos originais podem ser revertidos.");
            }

            GameAccount account = accountRepository.ensureAndLock(original.studentId(), now);

            Optional<GameLedgerEntry> existingReplay =
                    ledgerRepository.findReversalBySourceAndIdempotencyKey(
                            original.id(), command.idempotencyKey());
            if (existingReplay.isPresent()) {
                GameBalance currentBal =
                        balanceRepository.findOrCreate(
                                original.studentId(), original.assetType(), now);
                return new ReversalResult(
                        existingReplay.get(),
                        account.currentLevel(),
                        account.currentLevel(),
                        currentBal.available(),
                        currentBal.debt());
            }

            long alreadyReversed = ledgerRepository.sumReversedPositiveAmount(original.id());
            if (alreadyReversed + command.amount() > original.delta()) {
                throw new GameException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Soma das reversões não pode exceder o valor do lançamento original.");
            }

            ZoneId studentZone = timezonePort.resolveTimezone(original.studentId());
            LocalDate effectiveDate = now.atZone(studentZone).toLocalDate();

            GameLedgerEntry reversal =
                    new GameLedgerEntry(
                            UUID.randomUUID(),
                            original.studentId(),
                            original.assetType(),
                            -command.amount(),
                            "REVERSAL",
                            original.id().toString(),
                            original.ruleId(),
                            original.ruleVersion(),
                            original.id(),
                            command.actor().actorId(),
                            command.reason().trim(),
                            command.idempotencyKey(),
                            effectiveDate,
                            now,
                            now);
            GameLedgerEntry savedReversal = ledgerRepository.insert(reversal);

            GameBalance balance =
                    balanceRepository.findOrCreate(original.studentId(), original.assetType(), now);
            balance.applyReversal(command.amount(), now);
            balanceRepository.save(balance);

            int previousLevel = account.currentLevel();
            if (original.assetType() == GameAssetType.XP) {
                account.applyNetXpAndReturnNewMilestoneLevels(balance.available(), now);
                accountRepository.update(account);
            }

            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "LedgerReversed.v1",
                            1,
                            savedReversal.id(),
                            now,
                            command.traceId(),
                            Map.of(
                                    "reversalEntryId", savedReversal.id().toString(),
                                    "sourceEntryId", original.id().toString(),
                                    "studentId", original.studentId().toString(),
                                    "assetType", original.assetType().name(),
                                    "amount", String.valueOf(command.amount()),
                                    "previousLevel", String.valueOf(previousLevel),
                                    "currentLevel", String.valueOf(account.currentLevel()),
                                    "originalEffectiveAt", original.effectiveAt().toString())));

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "GAME_LEDGER_REVERSED",
                            "GAME_LEDGER_ENTRY",
                            savedReversal.id().toString(),
                            AuditOutcome.SUCCESS,
                            "source=" + original.id() + ",amount=" + command.amount(),
                            command.traceId()));

            return new ReversalResult(
                    savedReversal,
                    previousLevel,
                    account.currentLevel(),
                    balance.available(),
                    balance.debt());
        });
    }

    @Override
    public AwardResult awardForEvent(AwardEventCommand command) {
        if (command.eventType() == GameEventType.LEVEL_UP) {
            throw new GameException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Bônus de nível é calculado automaticamente e não pode ser disparado"
                            + " manualmente.");
        }
        Instant now = timeProvider.now();
        Instant occurredAt = command.occurredAt() != null ? command.occurredAt() : now;

        return transactionPort.executeInTransaction(() -> {
            Optional<GameRule> maybeRule =
                    ruleRepository.findActiveByEventType(command.eventType());
            if (maybeRule.isEmpty()) {
                return new AwardResult(false, 0, 1, 0, "NO_ACTIVE_RULE");
            }
            GameRule rule = maybeRule.get();
            if (rule.activeFrom() != null && occurredAt.isBefore(rule.activeFrom())) {
                return new AwardResult(false, 0, 1, 0, "BEFORE_RULE_ACTIVE_FROM");
            }

            GameAccount account = accountRepository.ensureAndLock(command.studentId(), now);
            String sourceType = command.eventType().name();

            // Check duplicate award by source (replay idempotency)
            if (isAlreadyAwarded(command.studentId(), sourceType, command.sourceId(), rule)) {
                return new AwardResult(false, 0, account.currentLevel(), 0, "ALREADY_AWARDED");
            }

            ZoneId studentZone = timezonePort.resolveTimezone(command.studentId());
            LocalDate effectiveDate = occurredAt.atZone(studentZone).toLocalDate();

            if (rule.dailyCap() != null) {
                long todayCount =
                        ledgerRepository.countDistinctAwardSourcesOnDate(
                                command.studentId(), sourceType, effectiveDate);
                if (todayCount >= rule.dailyCap()) {
                    return new AwardResult(
                            false, 0, account.currentLevel(), 0, "DAILY_CAP_REACHED");
                }
            }

            int created = 0;
            if (rule.xpDelta() > 0) {
                creditAsset(
                        command.studentId(),
                        GameAssetType.XP,
                        rule.xpDelta(),
                        sourceType,
                        command.sourceId(),
                        rule,
                        effectiveDate,
                        occurredAt,
                        now,
                        command.traceId());
                created++;
            }
            if (rule.gcDelta() > 0) {
                creditAsset(
                        command.studentId(),
                        GameAssetType.GC,
                        rule.gcDelta(),
                        sourceType,
                        command.sourceId(),
                        rule,
                        effectiveDate,
                        occurredAt,
                        now,
                        command.traceId());
                created++;
            }
            if (rule.psDelta() > 0) {
                creditAsset(
                        command.studentId(),
                        GameAssetType.PS,
                        rule.psDelta(),
                        sourceType,
                        command.sourceId(),
                        rule,
                        effectiveDate,
                        occurredAt,
                        now,
                        command.traceId());
                created++;
            }

            GameBalance xpBalance =
                    balanceRepository.findOrCreate(command.studentId(), GameAssetType.XP, now);
            int previousHighest = account.highestLevelAchieved();
            int newlyAwardableLevels =
                    account.applyNetXpAndReturnNewMilestoneLevels(xpBalance.available(), now);
            accountRepository.update(account);

            int bonusesAwarded = 0;
            if (newlyAwardableLevels > 0) {
                Optional<GameRule> levelUpRuleOpt =
                        ruleRepository.findActiveByEventType(GameEventType.LEVEL_UP);
                if (levelUpRuleOpt.isPresent() && levelUpRuleOpt.get().gcDelta() > 0) {
                    GameRule levelRule = levelUpRuleOpt.get();
                    for (int lvl = previousHighest + 1;
                            lvl <= account.highestLevelAchieved();
                            lvl++) {
                        String levelSourceId = "level:" + lvl;
                        if (!ledgerRepository.existsAward(
                                command.studentId(),
                                GameAssetType.GC,
                                GameEventType.LEVEL_UP.name(),
                                levelSourceId,
                                levelRule.versionNumber())) {
                            creditAsset(
                                    command.studentId(),
                                    GameAssetType.GC,
                                    levelRule.gcDelta(),
                                    GameEventType.LEVEL_UP.name(),
                                    levelSourceId,
                                    levelRule,
                                    effectiveDate,
                                    occurredAt,
                                    now,
                                    command.traceId());
                            created++;
                            bonusesAwarded++;
                        }
                    }
                }
            }

            return new AwardResult(true, created, account.currentLevel(), bonusesAwarded, null);
        });
    }

    @Override
    public int reverseAwardsBySource(ReverseBySourceCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            List<GameLedgerEntry> originals =
                    ledgerRepository.findOriginalAwardsBySource(
                            command.studentId(), command.sourceType(), command.sourceId());
            if (originals.isEmpty()) {
                return 0;
            }
            GameAccount account = accountRepository.ensureAndLock(command.studentId(), now);
            ZoneId studentZone = timezonePort.resolveTimezone(command.studentId());
            LocalDate effectiveDate = now.atZone(studentZone).toLocalDate();
            int reversedCount = 0;

            for (GameLedgerEntry original : originals) {
                if (command.idempotencyKey() != null
                        && ledgerRepository
                                .findReversalBySourceAndIdempotencyKey(
                                        original.id(), command.idempotencyKey())
                                .isPresent()) {
                    continue;
                }
                long alreadyReversed = ledgerRepository.sumReversedPositiveAmount(original.id());
                long remaining = original.delta() - alreadyReversed;
                if (remaining <= 0) {
                    continue;
                }
                GameLedgerEntry reversal =
                        new GameLedgerEntry(
                                UUID.randomUUID(),
                                original.studentId(),
                                original.assetType(),
                                -remaining,
                                "REVERSAL",
                                original.id().toString(),
                                original.ruleId(),
                                original.ruleVersion(),
                                original.id(),
                                command.actorId(),
                                command.reason(),
                                command.idempotencyKey(),
                                effectiveDate,
                                now,
                                now);
                GameLedgerEntry savedReversal = ledgerRepository.insert(reversal);
                GameBalance balance =
                        balanceRepository.findOrCreate(
                                original.studentId(), original.assetType(), now);
                balance.applyReversal(remaining, now);
                balanceRepository.save(balance);

                int previousLevel = account.currentLevel();
                if (original.assetType() == GameAssetType.XP) {
                    account.applyNetXpAndReturnNewMilestoneLevels(balance.available(), now);
                    accountRepository.update(account);
                }

                outboxPublisher.publish(
                        new DomainEventEnvelope(
                                UUID.randomUUID(),
                                "LedgerReversed.v1",
                                1,
                                savedReversal.id(),
                                now,
                                command.traceId() != null ? command.traceId() : "habit-revoke",
                                Map.of(
                                        "reversalEntryId", savedReversal.id().toString(),
                                        "sourceEntryId", original.id().toString(),
                                        "studentId", original.studentId().toString(),
                                        "assetType", original.assetType().name(),
                                        "amount", String.valueOf(remaining),
                                        "previousLevel", String.valueOf(previousLevel),
                                        "currentLevel", String.valueOf(account.currentLevel()),
                                        "originalEffectiveAt", original.effectiveAt().toString())));
                reversedCount++;
            }
            return reversedCount;
        });
    }

    @Override
    public ReconciliationReport reconcileBalances(UUID studentId) {
        Instant now = timeProvider.now();
        Map<GameAssetType, GameBalance> projected = balanceRepository.findByStudentId(studentId);
        Map<GameAssetType, Long> ledgerSums = ledgerRepository.sumNetDeltaByAsset(studentId);

        long xpProj =
                projected
                        .getOrDefault(
                                GameAssetType.XP,
                                GameBalance.zero(studentId, GameAssetType.XP, now))
                        .available();
        long xpLedger = Math.max(0L, ledgerSums.getOrDefault(GameAssetType.XP, 0L));

        long gcProjNet =
                projected
                        .getOrDefault(
                                GameAssetType.GC,
                                GameBalance.zero(studentId, GameAssetType.GC, now))
                        .netBalance();
        long gcLedgerNet = ledgerSums.getOrDefault(GameAssetType.GC, 0L);

        long psProj =
                projected
                        .getOrDefault(
                                GameAssetType.PS,
                                GameBalance.zero(studentId, GameAssetType.PS, now))
                        .available();
        long psLedger = Math.max(0L, ledgerSums.getOrDefault(GameAssetType.PS, 0L));

        boolean balanced =
                (xpProj == xpLedger) && (gcProjNet == gcLedgerNet) && (psProj == psLedger);
        return new ReconciliationReport(
                studentId, balanced, xpProj, xpLedger, gcProjNet, gcLedgerNet, psProj, psLedger);
    }

    private boolean isAlreadyAwarded(
            UUID studentId, String sourceType, String sourceId, GameRule rule) {
        if (rule.xpDelta() > 0
                && ledgerRepository.existsAward(
                        studentId, GameAssetType.XP, sourceType, sourceId, rule.versionNumber())) {
            return true;
        }
        if (rule.gcDelta() > 0
                && ledgerRepository.existsAward(
                        studentId, GameAssetType.GC, sourceType, sourceId, rule.versionNumber())) {
            return true;
        }
        return rule.psDelta() > 0
                && ledgerRepository.existsAward(
                        studentId, GameAssetType.PS, sourceType, sourceId, rule.versionNumber());
    }

    private void creditAsset(
            UUID studentId,
            GameAssetType assetType,
            long amount,
            String sourceType,
            String sourceId,
            GameRule rule,
            LocalDate effectiveDate,
            Instant effectiveAt,
            Instant now,
            String traceId) {
        GameLedgerEntry entry =
                new GameLedgerEntry(
                        UUID.randomUUID(),
                        studentId,
                        assetType,
                        amount,
                        sourceType,
                        sourceId,
                        rule.id(),
                        rule.versionNumber(),
                        null,
                        null,
                        rule.description(),
                        null,
                        effectiveDate,
                        effectiveAt,
                        now);
        ledgerRepository.insert(entry);
        GameBalance balance = balanceRepository.findOrCreate(studentId, assetType, now);
        balance.credit(amount, now);
        balanceRepository.save(balance);

        outboxPublisher.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "LedgerPosted.v1",
                        1,
                        entry.id(),
                        now,
                        traceId != null ? traceId : "game-economy",
                        Map.of(
                                "entryId", entry.id().toString(),
                                "studentId", studentId.toString(),
                                "assetType", assetType.name(),
                                "delta", String.valueOf(amount),
                                "sourceType", sourceType,
                                "sourceId", sourceId,
                                "ruleVersion", String.valueOf(rule.versionNumber()),
                                "effectiveAt", effectiveAt.toString())));
    }

    @Override
    public boolean awardSeasonCloseGc(AwardSeasonCloseGcCommand command) {
        if (!featureSettings.rewardsEnabled() || command.gcAmount() <= 0) {
            return false;
        }
        Instant now = timeProvider.now();
        Instant effectiveAt = command.closedAt() != null ? command.closedAt() : now;
        String sourceType = GameEventType.SEASON_CLOSED.name();
        String sourceId = command.seasonId().toString();

        return transactionPort.executeInTransaction(() -> {
            accountRepository.ensureAndLock(command.studentId(), now);
            if (ledgerRepository.existsAward(
                    command.studentId(),
                    GameAssetType.GC,
                    sourceType,
                    sourceId,
                    command.ruleVersion())) {
                return false;
            }
            ZoneId studentZone = timezonePort.resolveTimezone(command.studentId());
            LocalDate effectiveDate = effectiveAt.atZone(studentZone).toLocalDate();
            GameLedgerEntry entry =
                    new GameLedgerEntry(
                            UUID.randomUUID(),
                            command.studentId(),
                            GameAssetType.GC,
                            command.gcAmount(),
                            sourceType,
                            sourceId,
                            null,
                            command.ruleVersion(),
                            null,
                            null,
                            "Recompensa de encerramento de temporada (" + command.tierName() + ")",
                            null,
                            effectiveDate,
                            effectiveAt,
                            now);
            ledgerRepository.insert(entry);
            GameBalance balance =
                    balanceRepository.findOrCreate(command.studentId(), GameAssetType.GC, now);
            balance.credit(command.gcAmount(), now);
            balanceRepository.save(balance);
            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "LedgerPosted.v1",
                            1,
                            entry.id(),
                            now,
                            command.traceId() != null ? command.traceId() : "season-close",
                            Map.of(
                                    "entryId", entry.id().toString(),
                                    "studentId", command.studentId().toString(),
                                    "assetType", GameAssetType.GC.name(),
                                    "delta", String.valueOf(command.gcAmount()),
                                    "sourceType", sourceType,
                                    "sourceId", sourceId,
                                    "ruleVersion", String.valueOf(command.ruleVersion()),
                                    "effectiveAt", effectiveAt.toString())));
            return true;
        });
    }

    @Override
    public void reserveGc(UUID studentId, long amount) {
        Instant now = timeProvider.now();
        transactionPort.executeInTransaction(() -> {
            accountRepository.ensureAndLock(studentId, now);
            GameBalance gc = balanceRepository.findOrCreate(studentId, GameAssetType.GC, now);
            gc.reserve(amount, now);
            balanceRepository.save(gc);
            return null;
        });
    }

    @Override
    public void releaseReservedGc(UUID studentId, long amount) {
        Instant now = timeProvider.now();
        transactionPort.executeInTransaction(() -> {
            accountRepository.ensureAndLock(studentId, now);
            GameBalance gc = balanceRepository.findOrCreate(studentId, GameAssetType.GC, now);
            gc.releaseReserved(amount, now);
            balanceRepository.save(gc);
            return null;
        });
    }

    @Override
    public void consumeReservedGc(
            UUID studentId, long amount, UUID redemptionId, String reason, String traceId) {
        Instant now = timeProvider.now();
        String sourceType = "REDEMPTION_FULFILLED";
        String sourceId = redemptionId.toString();
        transactionPort.executeInTransaction(() -> {
            accountRepository.ensureAndLock(studentId, now);
            if (ledgerRepository.existsAward(
                    studentId, GameAssetType.GC, sourceType, sourceId, 1)) {
                return null;
            }
            GameBalance gc = balanceRepository.findOrCreate(studentId, GameAssetType.GC, now);
            gc.consumeReserved(amount, now);
            balanceRepository.save(gc);

            ZoneId studentZone = timezonePort.resolveTimezone(studentId);
            LocalDate effectiveDate = now.atZone(studentZone).toLocalDate();
            GameLedgerEntry debit =
                    new GameLedgerEntry(
                            UUID.randomUUID(),
                            studentId,
                            GameAssetType.GC,
                            -amount,
                            sourceType,
                            sourceId,
                            null,
                            1,
                            null,
                            null,
                            reason != null && !reason.isBlank()
                                    ? reason.trim()
                                    : "Consumo de Grando Coins por resgate concluído",
                            null,
                            effectiveDate,
                            now,
                            now);
            ledgerRepository.insert(debit);
            return null;
        });
    }

    private static void requireOwnerWithMfa(AdminActor actor) {
        if (actor == null || actor.roles() == null || !actor.roles().contains("OWNER")) {
            throw new GameException(
                    ErrorCode.FORBIDDEN,
                    "Operação administrativa de economia restrita a OWNER autorizado.");
        }
        if (actor.mfaEnrollmentRequired()) {
            throw new GameException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para gerenciar economia.");
        }
    }

    private static String encodeCursor(Instant effectiveAt, UUID id) {
        String raw = effectiveAt.toString() + "|" + id;
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static DecodedCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new DecodedCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new GameException(ErrorCode.VALIDATION_ERROR, "Cursor de extrato inválido.");
        }
    }

    private record DecodedCursor(Instant effectiveAt, UUID id) {}
}
