package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.health.application.HealthFeatureSettings;
import io.github.jvpgjava.teamgrando.health.application.port.in.HealthUseCase;
import io.github.jvpgjava.teamgrando.health.application.port.out.BodyMeasurementRepository;
import io.github.jvpgjava.teamgrando.health.application.port.out.GoalReflectionRepository;
import io.github.jvpgjava.teamgrando.health.application.port.out.HealthAccessPort;
import io.github.jvpgjava.teamgrando.health.application.port.out.PrivateHealthGoalRepository;
import io.github.jvpgjava.teamgrando.health.application.usecase.HealthService;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HealthWiringConfig {

    @Bean
    public HealthFeatureSettings healthFeatureSettings(IdentityPolicySettings policySettings) {
        return new HealthFeatureSettings(policySettings.healthDataEnabled());
    }

    @Bean
    public HealthAccessPort healthAccessPort(
            ConsentRepository consentRepository,
            CoachAssignmentRepository coachAssignmentRepository,
            AccountRepository accountRepository) {
        return new HealthAccessPort() {
            @Override
            public boolean hasActiveHealthDataSharingConsent(UUID studentId) {
                return consentRepository.findByAccountId(studentId).stream()
                        .filter(c -> c.purpose() == ConsentPurpose.HEALTH_DATA_SHARING)
                        .max(Comparator.comparing(ConsentRecord::recordedAt))
                        .map(c -> c.choice() == ConsentChoice.GRANTED)
                        .orElse(false);
            }

            @Override
            public boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now) {
                return coachAssignmentRepository.hasActiveAssignment(coachId, studentId, now);
            }

            @Override
            public boolean studentExists(UUID studentId) {
                return accountRepository.findById(studentId).isPresent();
            }

            @Override
            public Optional<String> findAccountTimezone(UUID accountId) {
                return accountRepository.findById(accountId).map(Account::timezone);
            }
        };
    }

    @Bean
    public HealthUseCase healthUseCase(
            BodyMeasurementRepository measurementRepository,
            PrivateHealthGoalRepository goalRepository,
            GoalReflectionRepository reflectionRepository,
            HealthAccessPort accessPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            HealthFeatureSettings featureSettings) {
        return new HealthService(
                measurementRepository,
                goalRepository,
                reflectionRepository,
                accessPort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider,
                featureSettings);
    }
}
