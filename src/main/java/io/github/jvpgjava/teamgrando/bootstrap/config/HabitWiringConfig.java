package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.habit.application.port.in.HabitUseCase;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitAccessPort;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitAppealRepository;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitCheckinRepository;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitGoalRepository;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitMediaPort;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitReviewRepository;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitTemplateRepository;
import io.github.jvpgjava.teamgrando.habit.application.usecase.HabitService;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.AssetGrantRepository;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrant;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrantScope;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HabitWiringConfig {

    @Bean
    public HabitAccessPort habitAccessPort(CoachAssignmentRepository coachAssignmentRepository) {
        return coachAssignmentRepository::hasActiveAssignment;
    }

    @Bean
    public HabitMediaPort habitMediaPort(
            MediaAssetRepository mediaAssetRepository, AssetGrantRepository grantRepository) {
        return new HabitMediaPort() {
            @Override
            public Optional<MediaInfo> findById(UUID assetId) {
                return mediaAssetRepository
                        .findById(assetId)
                        .map(a ->
                                new MediaInfo(a.id(), a.ownerId(), a.status().name(), a.sha256()));
            }

            @Override
            public void grantReviewerReadAccess(
                    UUID assetId, UUID reviewerId, UUID grantedBy, Instant now) {
                if (!grantRepository.hasActiveGrant(assetId, reviewerId, AssetGrantScope.READ)) {
                    grantRepository.save(
                            new AssetGrant(
                                    UUID.randomUUID(),
                                    assetId,
                                    reviewerId,
                                    AssetGrantScope.READ,
                                    grantedBy,
                                    now,
                                    null));
                }
            }
        };
    }

    @Bean
    public HabitUseCase habitUseCase(
            HabitTemplateRepository templateRepository,
            HabitGoalRepository goalRepository,
            HabitCheckinRepository checkinRepository,
            HabitReviewRepository reviewRepository,
            HabitAppealRepository appealRepository,
            HabitMediaPort mediaPort,
            HabitAccessPort accessPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new HabitService(
                templateRepository,
                goalRepository,
                checkinRepository,
                reviewRepository,
                appealRepository,
                mediaPort,
                accessPort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider);
    }
}
