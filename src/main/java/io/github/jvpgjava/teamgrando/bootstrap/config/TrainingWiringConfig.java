package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.training.application.port.in.ExerciseCatalogUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingAssignmentUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingPlanUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.WorkoutSessionUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseMediaReadPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.PlanVersionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.StudentAccessPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingAssignmentRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingPlanRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutCorrectionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutSessionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutSetRepository;
import io.github.jvpgjava.teamgrando.training.application.usecase.ExerciseCatalogService;
import io.github.jvpgjava.teamgrando.training.application.usecase.TrainingAssignmentService;
import io.github.jvpgjava.teamgrando.training.application.usecase.TrainingPlanService;
import io.github.jvpgjava.teamgrando.training.application.usecase.WorkoutSessionService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TrainingWiringConfig {

    @Bean
    public StudentAccessPort studentAccessPort(
            AccountRepository accountRepository,
            CoachAssignmentRepository coachAssignmentRepository) {
        return new StudentAccessPort() {
            @Override
            public boolean isActiveStudent(UUID accountId) {
                return accountRepository
                        .findById(accountId)
                        .filter(a -> a.status() == AccountStatus.ACTIVE)
                        .filter(a -> a.roles().contains(Role.STUDENT))
                        .isPresent();
            }

            @Override
            public boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now) {
                return coachAssignmentRepository.hasActiveAssignment(coachId, studentId, now);
            }
        };
    }

    @Bean
    public ExerciseMediaReadPort exerciseMediaReadPort(MediaAssetRepository mediaAssetRepository) {
        return mediaAssetId ->
                mediaAssetRepository
                        .findById(mediaAssetId)
                        .map(asset ->
                                new ExerciseMediaReadPort.MediaSnapshot(
                                        asset.id(),
                                        asset.status().name(),
                                        asset.kind().name(),
                                        asset.ownerId()));
    }

    @Bean
    public ExerciseCatalogUseCase exerciseCatalogUseCase(
            ExerciseRepository exerciseRepository,
            ExerciseMediaReadPort mediaReadPort,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new ExerciseCatalogService(
                exerciseRepository, mediaReadPort, auditUseCase, transactionPort, timeProvider);
    }

    @Bean
    public TrainingPlanUseCase trainingPlanUseCase(
            TrainingPlanRepository planRepository,
            PlanVersionRepository versionRepository,
            ExerciseRepository exerciseRepository,
            ExerciseMediaReadPort mediaReadPort,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new TrainingPlanService(
                planRepository,
                versionRepository,
                exerciseRepository,
                mediaReadPort,
                auditUseCase,
                transactionPort,
                timeProvider);
    }

    @Bean
    public TrainingAssignmentUseCase trainingAssignmentUseCase(
            TrainingAssignmentRepository assignmentRepository,
            PlanVersionRepository versionRepository,
            TrainingPlanRepository planRepository,
            ExerciseRepository exerciseRepository,
            StudentAccessPort studentAccessPort,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new TrainingAssignmentService(
                assignmentRepository,
                versionRepository,
                planRepository,
                exerciseRepository,
                studentAccessPort,
                auditUseCase,
                transactionPort,
                timeProvider);
    }

    @Bean
    public WorkoutSessionUseCase workoutSessionUseCase(
            WorkoutSessionRepository sessionRepository,
            WorkoutSetRepository setRepository,
            WorkoutCorrectionRepository correctionRepository,
            TrainingAssignmentRepository assignmentRepository,
            PlanVersionRepository planVersionRepository,
            ExerciseRepository exerciseRepository,
            StudentAccessPort studentAccessPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new WorkoutSessionService(
                sessionRepository,
                setRepository,
                correctionRepository,
                assignmentRepository,
                planVersionRepository,
                exerciseRepository,
                studentAccessPort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider);
    }
}
