package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.common.event.DomainEventHandler;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.progression.application.port.in.ProgressionUseCase;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionAccessPort;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionProjectionRepository;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionSourcePort;
import io.github.jvpgjava.teamgrando.progression.application.usecase.ProgressionService;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProgressionWiringConfig {

    @Bean
    public ProgressionAccessPort progressionAccessPort(
            CoachAssignmentRepository coachAssignmentRepository) {
        return coachAssignmentRepository::hasActiveAssignment;
    }

    @Bean
    public ProgressionUseCase progressionUseCase(
            ProgressionSourcePort sourcePort,
            ProgressionProjectionRepository projectionRepository,
            ProgressionAccessPort accessPort,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new ProgressionService(
                sourcePort, projectionRepository, accessPort, transactionPort, timeProvider);
    }

    @Bean
    public DomainEventHandler progressionWorkoutEventHandler(
            ProgressionUseCase progressionUseCase) {
        return event -> {
            if ("WorkoutCompleted.v1".equals(event.type())
                    || "WorkoutCorrected.v1".equals(event.type())) {
                String studentRaw = event.payload().get("studentId");
                String sessionRaw = event.payload().get("sessionId");
                if (studentRaw != null && !studentRaw.isBlank()) {
                    progressionUseCase.rebuildForEvent(
                            new ProgressionUseCase.RebuildEventCommand(
                                    UUID.fromString(studentRaw),
                                    sessionRaw != null && !sessionRaw.isBlank()
                                            ? UUID.fromString(sessionRaw)
                                            : event.aggregateId(),
                                    event.eventId(),
                                    event.type()));
                }
            }
        };
    }
}
