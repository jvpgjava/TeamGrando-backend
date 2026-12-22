package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.DomainEventHandler;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.game.application.GameFeatureSettings;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.game.application.port.out.GameAccountRepository;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAccount;
import io.github.jvpgjava.teamgrando.season.application.port.in.SeasonUseCase;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonEconomyPort;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonParticipationRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonPeriodRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonScoreRepository;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonSnapshotRepository;
import io.github.jvpgjava.teamgrando.season.application.usecase.SeasonService;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SeasonWiringConfig {

    @Bean
    public SeasonEconomyPort seasonEconomyPort(
            GameAccountRepository gameAccountRepository,
            GameEconomyUseCase gameEconomyUseCase,
            GameFeatureSettings gameFeatureSettings) {
        return new SeasonEconomyPort() {
            @Override
            public boolean rewardsEnabled() {
                return gameFeatureSettings.rewardsEnabled();
            }

            @Override
            public int resolveStudentLevel(UUID studentId) {
                return gameAccountRepository
                        .findByStudentId(studentId)
                        .map(GameAccount::currentLevel)
                        .orElse(1);
            }

            @Override
            public Map<UUID, Integer> resolveStudentLevels(Set<UUID> studentIds) {
                Map<UUID, Integer> result = new HashMap<>();
                for (UUID id : studentIds) {
                    result.put(id, resolveStudentLevel(id));
                }
                return result;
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
                return gameEconomyUseCase.awardSeasonCloseGc(
                        new GameEconomyUseCase.AwardSeasonCloseGcCommand(
                                studentId,
                                seasonId,
                                ruleVersion,
                                gcAmount,
                                tierName,
                                closedAt,
                                traceId));
            }
        };
    }

    @Bean
    public SeasonUseCase seasonUseCase(
            SeasonPeriodRepository periodRepository,
            SeasonParticipationRepository participationRepository,
            SeasonScoreRepository scoreRepository,
            SeasonSnapshotRepository snapshotRepository,
            SeasonEconomyPort economyPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new SeasonService(
                periodRepository,
                participationRepository,
                scoreRepository,
                snapshotRepository,
                economyPort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider);
    }

    @Bean
    public DomainEventHandler seasonLedgerEventHandler(SeasonUseCase seasonUseCase) {
        return event -> {
            if ("LedgerPosted.v1".equals(event.type())
                    && "PS".equals(event.payload().get("assetType"))) {
                String studentRaw = event.payload().get("studentId");
                String entryRaw = event.payload().get("entryId");
                String deltaRaw = event.payload().get("delta");
                String effectiveAtRaw = event.payload().get("effectiveAt");
                if (studentRaw != null && entryRaw != null && deltaRaw != null) {
                    Instant occurredAt =
                            effectiveAtRaw != null && !effectiveAtRaw.isBlank()
                                    ? Instant.parse(effectiveAtRaw)
                                    : event.occurredAt();
                    seasonUseCase.applySeasonalPointsEvent(
                            new SeasonUseCase.SeasonalPointsEventCommand(
                                    UUID.fromString(studentRaw),
                                    UUID.fromString(entryRaw),
                                    Long.parseLong(deltaRaw),
                                    occurredAt,
                                    event.traceId()));
                }
            } else if ("LedgerReversed.v1".equals(event.type())
                    && "PS".equals(event.payload().get("assetType"))) {
                String studentRaw = event.payload().get("studentId");
                String reversalRaw = event.payload().get("reversalEntryId");
                String amountRaw = event.payload().get("amount");
                String origEffRaw = event.payload().get("originalEffectiveAt");
                if (studentRaw != null && reversalRaw != null && amountRaw != null) {
                    Instant occurredAt =
                            origEffRaw != null && !origEffRaw.isBlank()
                                    ? Instant.parse(origEffRaw)
                                    : event.occurredAt();
                    seasonUseCase.applySeasonalPointsEvent(
                            new SeasonUseCase.SeasonalPointsEventCommand(
                                    UUID.fromString(studentRaw),
                                    UUID.fromString(reversalRaw),
                                    -Long.parseLong(amountRaw),
                                    occurredAt,
                                    event.traceId()));
                }
            }
        };
    }
}
