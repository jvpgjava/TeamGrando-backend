package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.DomainEventHandler;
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
import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(GameFeatureProperties.class)
public class GameWiringConfig {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Sao_Paulo");

    @Bean
    public GameFeatureSettings gameFeatureSettings(GameFeatureProperties props) {
        return new GameFeatureSettings(props.rewardsEnabled(), props.cashPrizesEnabled());
    }

    @Bean
    public StudentTimezonePort studentTimezonePort(AccountRepository accountRepository) {
        return studentId ->
                accountRepository
                        .findById(studentId)
                        .map(a -> {
                            try {
                                return ZoneId.of(a.timezone());
                            } catch (RuntimeException ex) {
                                return DEFAULT_ZONE;
                            }
                        })
                        .orElse(DEFAULT_ZONE);
    }

    @Bean
    public GameEconomyUseCase gameEconomyUseCase(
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
        return new GameEconomyService(
                accountRepository,
                balanceRepository,
                ruleRepository,
                ledgerRepository,
                timezonePort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider,
                featureSettings);
    }

    @Bean
    public DomainEventHandler gameWorkoutEventHandler(GameEconomyUseCase gameEconomyUseCase) {
        return event -> {
            if ("WorkoutCompleted.v1".equals(event.type())) {
                String studentRaw = event.payload().get("studentId");
                String sessionRaw = event.payload().get("sessionId");
                String validSetsRaw = event.payload().get("validSets");
                String finishedAtRaw = event.payload().get("finishedAt");
                long validSets =
                        validSetsRaw != null && !validSetsRaw.isBlank()
                                ? Long.parseLong(validSetsRaw)
                                : 0L;
                if (studentRaw != null && sessionRaw != null && validSets > 0) {
                    Instant finishedAt =
                            finishedAtRaw != null && !finishedAtRaw.isBlank()
                                    ? Instant.parse(finishedAtRaw)
                                    : event.occurredAt();
                    gameEconomyUseCase.awardForEvent(
                            new GameEconomyUseCase.AwardEventCommand(
                                    UUID.fromString(studentRaw),
                                    GameEventType.WORKOUT_COMPLETED,
                                    sessionRaw,
                                    finishedAt,
                                    event.traceId()));
                }
            } else if ("HabitApproved.v1".equals(event.type())) {
                String studentRaw = event.payload().get("studentId");
                String checkinRaw = event.payload().get("checkinId");
                String occurredRaw = event.payload().get("occurredAt");
                if (studentRaw != null && checkinRaw != null) {
                    Instant occurred =
                            occurredRaw != null && !occurredRaw.isBlank()
                                    ? Instant.parse(occurredRaw)
                                    : event.occurredAt();
                    gameEconomyUseCase.awardForEvent(
                            new GameEconomyUseCase.AwardEventCommand(
                                    UUID.fromString(studentRaw),
                                    GameEventType.HABIT_APPROVED,
                                    checkinRaw,
                                    occurred,
                                    event.traceId()));
                }
            } else if ("HabitRevoked.v1".equals(event.type())) {
                String studentRaw = event.payload().get("studentId");
                String checkinRaw = event.payload().get("checkinId");
                String reviewerRaw = event.payload().get("reviewerId");
                if (studentRaw != null && checkinRaw != null) {
                    gameEconomyUseCase.reverseAwardsBySource(
                            new GameEconomyUseCase.ReverseBySourceCommand(
                                    UUID.fromString(studentRaw),
                                    GameEventType.HABIT_APPROVED.name(),
                                    checkinRaw,
                                    reviewerRaw != null && !reviewerRaw.isBlank()
                                            ? UUID.fromString(reviewerRaw)
                                            : null,
                                    "Reversão automática por revogação de check-in de hábito",
                                    event.eventId(),
                                    event.traceId()));
                }
            } else if ("ReflectionRecorded.v1".equals(event.type())) {
                String studentRaw = event.payload().get("studentId");
                String logRaw = event.payload().get("logId");
                String occurredRaw = event.payload().get("occurredAt");
                if (studentRaw != null && logRaw != null) {
                    Instant occurred =
                            occurredRaw != null && !occurredRaw.isBlank()
                                    ? Instant.parse(occurredRaw)
                                    : event.occurredAt();
                    gameEconomyUseCase.awardForEvent(
                            new GameEconomyUseCase.AwardEventCommand(
                                    UUID.fromString(studentRaw),
                                    GameEventType.REFLECTION_RECORDED,
                                    logRaw,
                                    occurred,
                                    event.traceId()));
                }
            }
        };
    }
}
