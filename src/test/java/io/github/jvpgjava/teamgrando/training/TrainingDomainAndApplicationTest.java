package io.github.jvpgjava.teamgrando.training;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.training.application.port.in.ExerciseCatalogUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingAssignmentUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingPlanUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseMediaReadPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.PlanVersionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.StudentAccessPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingAssignmentRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingPlanRepository;
import io.github.jvpgjava.teamgrando.training.application.usecase.ExerciseCatalogService;
import io.github.jvpgjava.teamgrando.training.application.usecase.TrainingAssignmentService;
import io.github.jvpgjava.teamgrando.training.application.usecase.TrainingPlanService;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.AssignmentStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseUnit;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ReplacementPolicy;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingPlan;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class TrainingDomainAndApplicationTest {

    @Test
    void domainValidatesExerciseModalitiesRangesOrdinalsAndImmutability() {
        Instant now = Instant.parse("2026-12-19T22:00:00Z");
        UUID coachId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        // Modality/unit mismatch rejected with 422
        assertThatThrownBy(() ->
                        Exercise.create(
                                "Supino",
                                "Peito",
                                ExerciseModality.EXTERNAL_WEIGHT,
                                ExerciseUnit.SECONDS,
                                "Empurrar barra",
                                null,
                                null,
                                null,
                                null,
                                false,
                                coachId,
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        Exercise.create(
                                "Prancha",
                                "Core",
                                ExerciseModality.TIME,
                                ExerciseUnit.REPS,
                                "Manter alinhamento",
                                null,
                                null,
                                null,
                                null,
                                false,
                                coachId,
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Media attached without license or accessibility caption rejected
        assertThatThrownBy(() ->
                        Exercise.create(
                                "Agachamento",
                                "Pernas",
                                ExerciseModality.EXTERNAL_WEIGHT,
                                ExerciseUnit.KG,
                                "Agachar controlado",
                                null,
                                "Equipe",
                                null,
                                mediaId,
                                true,
                                coachId,
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        Exercise.create(
                                "Agachamento",
                                "Pernas",
                                ExerciseModality.EXTERNAL_WEIGHT,
                                ExerciseUnit.KG,
                                "Agachar controlado",
                                null,
                                "Equipe",
                                "CC-BY-4.0",
                                mediaId,
                                true,
                                coachId,
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // mediaRequired without mediaAssetId rejected
        assertThatThrownBy(() ->
                        Exercise.create(
                                "Agachamento",
                                "Pernas",
                                ExerciseModality.EXTERNAL_WEIGHT,
                                ExerciseUnit.KG,
                                "Agachar controlado",
                                "Legenda",
                                null,
                                null,
                                null,
                                true,
                                coachId,
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Invalid prescribed ranges / ordinals
        UUID exId = UUID.randomUUID();
        assertThatThrownBy(() ->
                        new PrescribedExercise(
                                UUID.randomUUID(), exId, 1, 3, 12, 8, null, 60, null, null))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        new PrescribedExercise(
                                UUID.randomUUID(), exId, 0, 3, 8, 12, null, 60, null, null))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        new PrescribedExercise(
                                UUID.randomUUID(), exId, 1, 0, 8, 12, null, 60, null, null))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        new PrescribedExercise(
                                UUID.randomUUID(), exId, 1, 3, null, null, null, 60, null, null))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Non-sequential ordinals in PlanDay and PlanVersion rejected
        PrescribedExercise validEx =
                new PrescribedExercise(
                        UUID.randomUUID(), exId, 2, 3, 8, 12, null, 60, "RPE 8", null);
        assertThatThrownBy(() -> new PlanDay(UUID.randomUUID(), 1, "Dia A", null, List.of(validEx)))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        PrescribedExercise timeEx =
                new PrescribedExercise(
                        UUID.randomUUID(), exId, 1, 3, null, null, 45, 30, null, null);
        assertThatThrownBy(() -> timeEx.validateAgainstModality(ExerciseModality.EXTERNAL_WEIGHT))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        PrescribedExercise repsEx =
                new PrescribedExercise(UUID.randomUUID(), exId, 1, 3, 8, 12, null, 60, null, null);
        assertThatThrownBy(() -> repsEx.validateAgainstModality(ExerciseModality.TIME))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Published version is immutable
        PlanVersion draft =
                PlanVersion.createInitialDraft(UUID.randomUUID(), "Plano A", null, coachId, now);
        assertThatThrownBy(() -> draft.createPublishedSnapshot(1, UUID.randomUUID(), coachId, now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        PlanDay day1 = new PlanDay(UUID.randomUUID(), 1, "Superiores", null, List.of(repsEx));
        draft.updateDraft("Plano A", "Desc", List.of(day1), now);
        PlanVersion published = draft.createPublishedSnapshot(1, UUID.randomUUID(), coachId, now);
        assertThat(published.status()).isEqualTo(PlanVersionStatus.PUBLISHED);
        assertThatThrownBy(() -> published.updateDraft("Alterado", null, List.of(day1), now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        published.archive(now);
        assertThat(published.status()).isEqualTo(PlanVersionStatus.ARCHIVED);

        // Assignment date range validation and revoke transition
        assertThatThrownBy(() ->
                        TrainingAssignment.create(
                                UUID.randomUUID(),
                                coachId,
                                published.id(),
                                LocalDate.of(2026, 12, 20),
                                LocalDate.of(2026, 12, 10),
                                null,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        TrainingAssignment assignment =
                TrainingAssignment.create(
                        UUID.randomUUID(),
                        coachId,
                        published.id(),
                        LocalDate.of(2026, 12, 20),
                        LocalDate.of(2026, 12, 30),
                        "Obs",
                        UUID.randomUUID(),
                        now);
        assignment.update(null, null, false, AssignmentStatus.REVOKED, null, now);
        assertThatThrownBy(() ->
                        assignment.update(null, null, false, AssignmentStatus.ACTIVE, null, now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void applicationServicesEnforceMediaReadyPublicationImmutabilityBolaAndReplacement() {
        AtomicReference<Instant> clockRef =
                new AtomicReference<>(Instant.parse("2026-12-19T22:00:00Z"));
        TimeProvider clock = clockRef::get;
        TransactionPort tx =
                new TransactionPort() {
                    @Override
                    public <T> T executeInTransaction(Supplier<T> action) {
                        return action.get();
                    }
                };
        List<AuditRecord> auditTrail = new ArrayList<>();
        RecordAuditUseCase auditUseCase =
                cmd ->
                        auditTrail.add(
                                new AuditRecord(
                                        UUID.randomUUID(),
                                        cmd.actorAccountId(),
                                        cmd.action(),
                                        cmd.targetType(),
                                        cmd.targetId(),
                                        cmd.outcome(),
                                        cmd.reason(),
                                        cmd.traceId(),
                                        clock.now()));

        InMemoryExerciseRepo exerciseRepo = new InMemoryExerciseRepo();
        InMemoryPlanRepo planRepo = new InMemoryPlanRepo();
        InMemoryVersionRepo versionRepo = new InMemoryVersionRepo();
        InMemoryAssignmentRepo assignmentRepo = new InMemoryAssignmentRepo();

        UUID quarantinedMediaId = UUID.randomUUID();
        UUID rejectedMediaId = UUID.randomUUID();
        Map<UUID, ExerciseMediaReadPort.MediaSnapshot> mediaStore = new HashMap<>();
        mediaStore.put(
                quarantinedMediaId,
                new ExerciseMediaReadPort.MediaSnapshot(
                        quarantinedMediaId, "QUARANTINED", "VIDEO", UUID.randomUUID()));
        mediaStore.put(
                rejectedMediaId,
                new ExerciseMediaReadPort.MediaSnapshot(
                        rejectedMediaId, "REJECTED", "VIDEO", UUID.randomUUID()));
        ExerciseMediaReadPort mediaReadPort = id -> Optional.ofNullable(mediaStore.get(id));

        UUID coachA = UUID.randomUUID();
        UUID coachB = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID studentActive = UUID.randomUUID();
        UUID studentInactive = UUID.randomUUID();
        Set<UUID> activeStudents = Set.of(studentActive);
        Set<String> activeLinks = new HashSet<>(Set.of(coachA + ":" + studentActive));

        StudentAccessPort studentAccessPort =
                new StudentAccessPort() {
                    @Override
                    public boolean isActiveStudent(UUID accountId) {
                        return activeStudents.contains(accountId);
                    }

                    @Override
                    public boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now) {
                        return activeLinks.contains(coachId + ":" + studentId);
                    }
                };

        ExerciseCatalogService catalogService =
                new ExerciseCatalogService(exerciseRepo, mediaReadPort, auditUseCase, tx, clock);
        TrainingPlanService planService =
                new TrainingPlanService(
                        planRepo,
                        versionRepo,
                        exerciseRepo,
                        mediaReadPort,
                        auditUseCase,
                        tx,
                        clock);
        TrainingAssignmentService assignmentService =
                new TrainingAssignmentService(
                        assignmentRepo,
                        versionRepo,
                        planRepo,
                        exerciseRepo,
                        studentAccessPort,
                        auditUseCase,
                        tx,
                        clock);

        // Student cannot create exercise
        assertThatThrownBy(() ->
                        catalogService.createExercise(
                                new ExerciseCatalogUseCase.CreateExerciseCommand(
                                        studentActive,
                                        Set.of("STUDENT"),
                                        false,
                                        "Supino",
                                        "Peito",
                                        ExerciseModality.EXTERNAL_WEIGHT,
                                        ExerciseUnit.KG,
                                        "Instruções",
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        "t-1")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Rejected media cannot be attached
        assertThatThrownBy(() ->
                        catalogService.createExercise(
                                new ExerciseCatalogUseCase.CreateExerciseCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        "Supino",
                                        "Peito",
                                        ExerciseModality.EXTERNAL_WEIGHT,
                                        ExerciseUnit.KG,
                                        "Instruções",
                                        "Legenda",
                                        "Interna",
                                        "Proprietária",
                                        rejectedMediaId,
                                        true,
                                        "t-2")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Owner without MFA is blocked with MFA_REQUIRED
        assertThatThrownBy(() ->
                        catalogService.createExercise(
                                new ExerciseCatalogUseCase.CreateExerciseCommand(
                                        ownerId,
                                        Set.of("OWNER"),
                                        true,
                                        "Supino",
                                        "Peito",
                                        ExerciseModality.EXTERNAL_WEIGHT,
                                        ExerciseUnit.KG,
                                        "Instruções",
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        "t-mfa")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        // Create exercise with quarantined required media
        Exercise bench =
                catalogService.createExercise(
                        new ExerciseCatalogUseCase.CreateExerciseCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                "Supino Reto",
                                "Peito",
                                ExerciseModality.EXTERNAL_WEIGHT,
                                ExerciseUnit.KG,
                                "Descer até o peito com controle",
                                "Demonstração em vídeo do supino reto",
                                "Team Grando Studio",
                                "Proprietária",
                                quarantinedMediaId,
                                true,
                                "t-3"));

        // Create plan & update draft with stale check
        TrainingPlanUseCase.PlanSummaryResult plan =
                planService.createPlan(
                        new TrainingPlanUseCase.CreatePlanCommand(
                                coachA, Set.of("COACH"), false, "Hipertrofia A", "Base", "t-4"));

        // Another coach cannot read or edit draft
        assertThatThrownBy(() ->
                        planService.getDraft(
                                new TrainingPlanUseCase.GetDraftQuery(
                                        coachB, Set.of("COACH"), false, plan.plan().id())))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Stale draft version -> 412 STALE_VERSION
        TrainingPlanUseCase.DayInput dayA =
                new TrainingPlanUseCase.DayInput(
                        1,
                        "Dia A - Peito",
                        "Foco técnica",
                        List.of(
                                new TrainingPlanUseCase.PrescribedExerciseInput(
                                        bench.id(), 1, 4, 8, 12, null, 90, "RPE 8", null)));
        assertThatThrownBy(() ->
                        planService.updateDraft(
                                new TrainingPlanUseCase.UpdateDraftCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        plan.plan().id(),
                                        "Hipertrofia A",
                                        "Base",
                                        List.of(dayA),
                                        99L,
                                        "t-5")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);

        TrainingPlanUseCase.PlanVersionView updatedDraft =
                planService.updateDraft(
                        new TrainingPlanUseCase.UpdateDraftCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                plan.plan().id(),
                                "Hipertrofia A",
                                "Base",
                                List.of(dayA),
                                0L,
                                "t-6"));
        assertThat(updatedDraft.planVersion().version()).isEqualTo(1L);

        // Publish blocked while required media is QUARANTINED
        UUID publishKey1 = UUID.randomUUID();
        assertThatThrownBy(() ->
                        planService.publishPlan(
                                new TrainingPlanUseCase.PublishPlanCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        plan.plan().id(),
                                        publishKey1,
                                        "t-7")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Promote media to READY -> publish succeeds and is idempotent
        mediaStore.put(
                quarantinedMediaId,
                new ExerciseMediaReadPort.MediaSnapshot(
                        quarantinedMediaId, "READY", "VIDEO", coachA));
        TrainingPlanUseCase.PlanVersionView v1 =
                planService.publishPlan(
                        new TrainingPlanUseCase.PublishPlanCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                plan.plan().id(),
                                publishKey1,
                                "t-8"));
        TrainingPlanUseCase.PlanVersionView v1Replay =
                planService.publishPlan(
                        new TrainingPlanUseCase.PublishPlanCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                plan.plan().id(),
                                publishKey1,
                                "t-9"));
        assertThat(v1.planVersion().versionNumber()).isEqualTo(1);
        assertThat(v1Replay.planVersion().id()).isEqualTo(v1.planVersion().id());

        // Coach B without active link cannot assign to studentActive
        assertThatThrownBy(() ->
                        assignmentService.createAssignment(
                                new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                        coachB,
                                        Set.of("COACH"),
                                        false,
                                        studentActive,
                                        v1.planVersion().id(),
                                        LocalDate.of(2026, 12, 20),
                                        LocalDate.of(2027, 1, 20),
                                        ReplacementPolicy.SUPERSEDE_OVERLAPPING,
                                        null,
                                        UUID.randomUUID(),
                                        "t-10")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Inactive student rejected with 422
        assertThatThrownBy(() ->
                        assignmentService.createAssignment(
                                new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        studentInactive,
                                        v1.planVersion().id(),
                                        LocalDate.of(2026, 12, 20),
                                        null,
                                        ReplacementPolicy.SUPERSEDE_OVERLAPPING,
                                        null,
                                        UUID.randomUUID(),
                                        "t-11")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Draft version cannot be assigned
        assertThatThrownBy(() ->
                        assignmentService.createAssignment(
                                new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        studentActive,
                                        updatedDraft.planVersion().id(),
                                        LocalDate.of(2026, 12, 20),
                                        null,
                                        ReplacementPolicy.SUPERSEDE_OVERLAPPING,
                                        null,
                                        UUID.randomUUID(),
                                        "t-12")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Valid assignment + idempotency + overlapping replacement
        UUID assignKey1 = UUID.randomUUID();
        TrainingAssignmentUseCase.AssignmentDetailView assigned1 =
                assignmentService.createAssignment(
                        new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                studentActive,
                                v1.planVersion().id(),
                                LocalDate.of(2026, 12, 20),
                                LocalDate.of(2027, 1, 20),
                                ReplacementPolicy.SUPERSEDE_OVERLAPPING,
                                "Fase 1",
                                assignKey1,
                                "t-13"));
        TrainingAssignmentUseCase.AssignmentDetailView assigned1Replay =
                assignmentService.createAssignment(
                        new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                studentActive,
                                v1.planVersion().id(),
                                LocalDate.of(2026, 12, 20),
                                LocalDate.of(2027, 1, 20),
                                ReplacementPolicy.SUPERSEDE_OVERLAPPING,
                                "Fase 1",
                                assignKey1,
                                "t-14"));
        assertThat(assigned1Replay.assignment().id()).isEqualTo(assigned1.assignment().id());

        // Second overlapping assignment supersedes the first
        clockRef.set(clockRef.get().plusSeconds(10));
        TrainingAssignmentUseCase.AssignmentDetailView assigned2 =
                assignmentService.createAssignment(
                        new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                studentActive,
                                v1.planVersion().id(),
                                LocalDate.of(2027, 1, 1),
                                LocalDate.of(2027, 2, 1),
                                ReplacementPolicy.SUPERSEDE_OVERLAPPING,
                                "Fase 2",
                                UUID.randomUUID(),
                                "t-15"));
        assertThat(assignmentRepo.findById(assigned1.assignment().id()).orElseThrow().status())
                .isEqualTo(AssignmentStatus.SUPERSEDED);
        assertThat(assigned2.assignment().status()).isEqualTo(AssignmentStatus.ACTIVE);

        // Archive exercise -> historical assignment still renders exercise metadata, default
        // catalog hides it
        Exercise archivedBench =
                catalogService.updateExercise(
                        new ExerciseCatalogUseCase.UpdateExerciseCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                bench.id(),
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                false,
                                null,
                                true,
                                0L,
                                "t-16"));
        assertThat(archivedBench.archived()).isTrue();
        assertThat(
                        catalogService
                                .listExercises(
                                        new ExerciseCatalogUseCase.ListExercisesQuery(
                                                null, null, false, null, null, 10))
                                .items())
                .isEmpty();
        assertThat(
                        catalogService
                                .listExercises(
                                        new ExerciseCatalogUseCase.ListExercisesQuery(
                                                null, null, true, null, null, 10))
                                .items())
                .hasSize(1);
        assertThat(
                        assignmentService
                                .listMyTrainingPlans(
                                        new TrainingAssignmentUseCase.ListMyTrainingPlansQuery(
                                                studentActive, true, null, 10))
                                .items())
                .hasSize(1)
                .allSatisfy(item ->
                        assertThat(item.exercisesById().get(bench.id()).name())
                                .isEqualTo("Supino Reto"));
        assertThat(auditTrail).isNotEmpty();

        // Additional boundary tests: listPlans (coach BOLA + owner filter), cursor error,
        // updateAssignment BOLA/stale/valid, updateExercise clearMediaAsset & stale
        assertThatThrownBy(() ->
                        planService.listPlans(
                                new TrainingPlanUseCase.ListPlansQuery(
                                        coachA, Set.of("COACH"), false, coachB, null, 10)))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThat(
                        planService
                                .listPlans(
                                        new TrainingPlanUseCase.ListPlansQuery(
                                                ownerId, Set.of("OWNER"), false, coachA, null, 10))
                                .items())
                .hasSize(1);

        assertThatThrownBy(() ->
                        catalogService.listExercises(
                                new ExerciseCatalogUseCase.ListExercisesQuery(
                                        null, null, true, null, "not-a-valid-cursor", 10)))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        // Coach B cannot update assignment owned by Coach A
        assertThatThrownBy(() ->
                        assignmentService.updateAssignment(
                                new TrainingAssignmentUseCase.UpdateAssignmentCommand(
                                        coachB,
                                        Set.of("COACH"),
                                        false,
                                        assigned2.assignment().id(),
                                        null,
                                        null,
                                        false,
                                        AssignmentStatus.REVOKED,
                                        null,
                                        0L,
                                        "t-17")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Stale updateAssignment -> 412
        assertThatThrownBy(() ->
                        assignmentService.updateAssignment(
                                new TrainingAssignmentUseCase.UpdateAssignmentCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        assigned2.assignment().id(),
                                        null,
                                        null,
                                        true,
                                        null,
                                        "Sem fim",
                                        99L,
                                        "t-18")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);

        // Valid updateAssignment clearing validTo
        TrainingAssignmentUseCase.AssignmentDetailView updatedAssign =
                assignmentService.updateAssignment(
                        new TrainingAssignmentUseCase.UpdateAssignmentCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                assigned2.assignment().id(),
                                null,
                                null,
                                true,
                                null,
                                "Contínuo",
                                0L,
                                "t-19"));
        assertThat(updatedAssign.assignment().validTo()).isNull();

        // Update exercise unarchiving and clearing optional media
        Exercise unarchived =
                catalogService.updateExercise(
                        new ExerciseCatalogUseCase.UpdateExerciseCommand(
                                coachA,
                                Set.of("COACH"),
                                false,
                                bench.id(),
                                "Supino Reto Barra",
                                "Peitoral",
                                ExerciseModality.BODYWEIGHT,
                                ExerciseUnit.REPS,
                                "Controle excêntrico",
                                null,
                                null,
                                null,
                                null,
                                true,
                                false,
                                false,
                                1L,
                                "t-20"));
        assertThat(unarchived.archived()).isFalse();
        assertThat(unarchived.mediaAssetId()).isNull();

        // Stale updateExercise -> 412
        assertThatThrownBy(() ->
                        catalogService.updateExercise(
                                new ExerciseCatalogUseCase.UpdateExerciseCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        bench.id(),
                                        "Stale",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        null,
                                        null,
                                        0L,
                                        "t-21")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);

        // Empty student plans page
        assertThat(
                        assignmentService
                                .listMyTrainingPlans(
                                        new TrainingAssignmentUseCase.ListMyTrainingPlansQuery(
                                                UUID.randomUUID(), false, null, 0))
                                .items())
                .isEmpty();

        // Missing idempotency key on publish/assign -> 400 VALIDATION_ERROR
        assertThatThrownBy(() ->
                        planService.publishPlan(
                                new TrainingPlanUseCase.PublishPlanCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        plan.plan().id(),
                                        null,
                                        "t-22")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() ->
                        assignmentService.createAssignment(
                                new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                        coachA,
                                        Set.of("COACH"),
                                        false,
                                        studentActive,
                                        v1.planVersion().id(),
                                        LocalDate.of(2027, 3, 1),
                                        null,
                                        ReplacementPolicy.KEEP_CONCURRENT,
                                        null,
                                        null,
                                        "t-23")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    private static final class InMemoryExerciseRepo implements ExerciseRepository {
        private final Map<UUID, Exercise> store = new HashMap<>();

        @Override
        public Optional<Exercise> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Map<UUID, Exercise> findAllByIds(Collection<UUID> ids) {
            Map<UUID, Exercise> out = new HashMap<>();
            for (UUID id : ids) {
                if (store.containsKey(id)) {
                    out.put(id, store.get(id));
                }
            }
            return out;
        }

        @Override
        public List<Exercise> findPage(
                String muscleGroup,
                ExerciseModality modality,
                boolean includeArchived,
                String searchQuery,
                Instant cursorCreatedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(e -> includeArchived || !e.archived())
                    .filter(e ->
                            muscleGroup == null || e.muscleGroup().equalsIgnoreCase(muscleGroup))
                    .filter(e -> modality == null || e.modality() == modality)
                    .filter(e ->
                            searchQuery == null
                                    || e.name().toLowerCase().contains(searchQuery.toLowerCase()))
                    .sorted(
                            Comparator.comparing(Exercise::createdAt)
                                    .reversed()
                                    .thenComparing(Exercise::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public Exercise insert(Exercise exercise) {
            store.put(exercise.id(), exercise);
            return exercise;
        }

        @Override
        public Exercise updateCheckingVersion(Exercise exercise, long expectedVersion) {
            if (exercise.version() != expectedVersion) {
                throw new TrainingException(ErrorCode.STALE_VERSION, "stale");
            }
            exercise.setVersion(expectedVersion + 1);
            store.put(exercise.id(), exercise);
            return exercise;
        }
    }

    private static final class InMemoryPlanRepo implements TrainingPlanRepository {
        private final Map<UUID, TrainingPlan> store = new HashMap<>();

        @Override
        public Optional<TrainingPlan> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<TrainingPlan> findPage(
                UUID coachId, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
            return store.values().stream()
                    .filter(p -> coachId == null || coachId.equals(p.coachId()))
                    .sorted(
                            Comparator.comparing(TrainingPlan::createdAt)
                                    .reversed()
                                    .thenComparing(TrainingPlan::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public TrainingPlan insert(TrainingPlan plan) {
            store.put(plan.id(), plan);
            return plan;
        }

        @Override
        public TrainingPlan update(TrainingPlan plan) {
            plan.setVersion(plan.version() + 1);
            store.put(plan.id(), plan);
            return plan;
        }
    }

    private static final class InMemoryVersionRepo implements PlanVersionRepository {
        private final Map<UUID, PlanVersion> store = new HashMap<>();

        @Override
        public Optional<PlanVersion> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Map<UUID, PlanVersion> findAllByIds(Collection<UUID> ids) {
            Map<UUID, PlanVersion> out = new HashMap<>();
            for (UUID id : ids) {
                if (store.containsKey(id)) {
                    out.put(id, store.get(id));
                }
            }
            return out;
        }

        @Override
        public Optional<PlanVersion> findDraftByPlanId(UUID planId) {
            return store.values().stream()
                    .filter(v -> v.planId().equals(planId) && v.status() == PlanVersionStatus.DRAFT)
                    .findFirst();
        }

        @Override
        public Optional<PlanVersion> findByPlanIdAndPublishIdempotencyKey(
                UUID planId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(v ->
                            v.planId().equals(planId)
                                    && idempotencyKey.equals(v.publishIdempotencyKey()))
                    .findFirst();
        }

        @Override
        public int findMaxPublishedVersionNumber(UUID planId) {
            return store.values().stream()
                    .filter(v -> v.planId().equals(planId) && v.status() != PlanVersionStatus.DRAFT)
                    .mapToInt(PlanVersion::versionNumber)
                    .max()
                    .orElse(0);
        }

        @Override
        public List<PlanVersion> findPublishedSummariesByPlanIds(Collection<UUID> planIds) {
            return store.values().stream().filter(v -> planIds.contains(v.planId())).toList();
        }

        @Override
        public PlanVersion insert(PlanVersion version) {
            store.put(version.id(), version);
            return version;
        }

        @Override
        public PlanVersion updateDraftCheckingVersion(PlanVersion draft, long expectedVersion) {
            if (draft.version() != expectedVersion) {
                throw new TrainingException(ErrorCode.STALE_VERSION, "stale");
            }
            draft.setVersion(expectedVersion + 1);
            store.put(draft.id(), draft);
            return draft;
        }
    }

    private static final class InMemoryAssignmentRepo implements TrainingAssignmentRepository {
        private final Map<UUID, TrainingAssignment> store = new HashMap<>();

        @Override
        public Optional<TrainingAssignment> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<TrainingAssignment> findByCoachAndIdempotencyKey(
                UUID coachId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(a ->
                            a.coachId().equals(coachId)
                                    && idempotencyKey.equals(a.idempotencyKey()))
                    .findFirst();
        }

        @Override
        public List<TrainingAssignment> findActiveByStudentId(UUID studentId) {
            return store.values().stream()
                    .filter(a ->
                            a.studentId().equals(studentId)
                                    && a.status() == AssignmentStatus.ACTIVE)
                    .toList();
        }

        @Override
        public List<TrainingAssignment> findByStudentPage(
                UUID studentId,
                boolean activeOnly,
                Instant cursorCreatedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(a -> a.studentId().equals(studentId))
                    .filter(a -> !activeOnly || a.status() == AssignmentStatus.ACTIVE)
                    .sorted(
                            Comparator.comparing(TrainingAssignment::createdAt)
                                    .reversed()
                                    .thenComparing(
                                            TrainingAssignment::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public TrainingAssignment insert(TrainingAssignment assignment) {
            store.put(assignment.id(), assignment);
            return assignment;
        }

        @Override
        public TrainingAssignment update(TrainingAssignment assignment) {
            assignment.setVersion(assignment.version() + 1);
            store.put(assignment.id(), assignment);
            return assignment;
        }

        @Override
        public TrainingAssignment updateCheckingVersion(
                TrainingAssignment assignment, long expectedVersion) {
            if (assignment.version() != expectedVersion) {
                throw new TrainingException(ErrorCode.STALE_VERSION, "stale");
            }
            assignment.setVersion(expectedVersion + 1);
            store.put(assignment.id(), assignment);
            return assignment;
        }
    }
}
