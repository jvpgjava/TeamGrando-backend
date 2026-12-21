package io.github.jvpgjava.teamgrando.habit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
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
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import io.github.jvpgjava.teamgrando.habit.domain.model.AppealStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitAppeal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitCheckin;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitFrequency;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoalStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitReview;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitTemplate;
import io.github.jvpgjava.teamgrando.habit.domain.model.ProofPolicy;
import io.github.jvpgjava.teamgrando.habit.domain.model.ReviewDecision;
import java.time.Instant;
import java.time.LocalDate;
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

class HabitDomainAndApplicationTest {

    private InMemoryTemplateRepo templateRepo;
    private InMemoryGoalRepo goalRepo;
    private InMemoryCheckinRepo checkinRepo;
    private InMemoryReviewRepo reviewRepo;
    private InMemoryAppealRepo appealRepo;
    private InMemoryMediaPort mediaPort;
    private InMemoryAccessPort accessPort;
    private List<DomainEventEnvelope> outbox;
    private List<RecordAuditUseCase.RecordAuditCommand> audits;
    private MutableTimeProvider clock;
    private HabitService service;

    private UUID ownerId;
    private UUID coachA;
    private UUID coachB;
    private UUID studentA;
    private UUID studentB;
    private HabitUseCase.Actor ownerActor;
    private HabitUseCase.Actor ownerNoMfaActor;
    private HabitUseCase.Actor coachAActor;
    private HabitUseCase.Actor coachBActor;
    private HabitUseCase.Actor studentActor;

    @BeforeEach
    void setUp() {
        templateRepo = new InMemoryTemplateRepo();
        goalRepo = new InMemoryGoalRepo();
        checkinRepo = new InMemoryCheckinRepo();
        reviewRepo = new InMemoryReviewRepo();
        appealRepo = new InMemoryAppealRepo();
        mediaPort = new InMemoryMediaPort();
        accessPort = new InMemoryAccessPort();
        outbox = new ArrayList<>();
        audits = new ArrayList<>();
        clock = new MutableTimeProvider(Instant.parse("2026-12-15T12:00:00Z"));

        OutboxPublisherPort outboxPublisher = outbox::add;
        RecordAuditUseCase auditUseCase = audits::add;
        TransactionPort txPort = Supplier::get;

        service =
                new HabitService(
                        templateRepo,
                        goalRepo,
                        checkinRepo,
                        reviewRepo,
                        appealRepo,
                        mediaPort,
                        accessPort,
                        outboxPublisher,
                        auditUseCase,
                        txPort,
                        clock);

        ownerId = UUID.randomUUID();
        coachA = UUID.randomUUID();
        coachB = UUID.randomUUID();
        studentA = UUID.randomUUID();
        studentB = UUID.randomUUID();
        ownerActor = new HabitUseCase.Actor(ownerId, Set.of("OWNER"), false);
        ownerNoMfaActor = new HabitUseCase.Actor(ownerId, Set.of("OWNER"), true);
        coachAActor = new HabitUseCase.Actor(coachA, Set.of("COACH"), false);
        coachBActor = new HabitUseCase.Actor(coachB, Set.of("COACH"), false);
        studentActor = new HabitUseCase.Actor(studentA, Set.of("STUDENT"), false);
        accessPort.link(coachA, studentA);
    }

    @Test
    void domainValidationsForFrequencyTemplateGoalCheckinReviewAndAppeal() {
        assertThat(HabitFrequency.DAILY.periodKey(LocalDate.of(2026, 12, 15)))
                .isEqualTo("2026-12-15");
        assertThat(HabitFrequency.WEEKLY.periodKey(LocalDate.of(2026, 12, 15)))
                .isEqualTo("2026-W51");

        Instant now = clock.now();
        assertThatThrownBy(() ->
                        HabitTemplate.create(
                                "BAD_PROOF",
                                "Foto obrigatória sem alternativa",
                                "Proibido",
                                HabitFrequency.DAILY,
                                ProofPolicy.REQUIRED_WITH_ALTERNATIVE,
                                "   ",
                                false,
                                ownerId,
                                now))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        HabitTemplate.create(
                                "   ",
                                "T",
                                "D",
                                HabitFrequency.DAILY,
                                ProofPolicy.NONE,
                                null,
                                true,
                                ownerId,
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitTemplate.create(
                                "INVALID SPACE!",
                                "T",
                                "D",
                                HabitFrequency.DAILY,
                                ProofPolicy.NONE,
                                null,
                                true,
                                ownerId,
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitTemplate.create(
                                "OK_CODE",
                                " ",
                                "D",
                                HabitFrequency.DAILY,
                                ProofPolicy.NONE,
                                null,
                                true,
                                ownerId,
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitTemplate.create(
                                "OK_CODE",
                                "a".repeat(141),
                                "D",
                                HabitFrequency.DAILY,
                                ProofPolicy.NONE,
                                null,
                                true,
                                ownerId,
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitTemplate.create(
                                "OK_CODE",
                                "Title",
                                "D",
                                HabitFrequency.DAILY,
                                ProofPolicy.OPTIONAL,
                                "a".repeat(301),
                                false,
                                ownerId,
                                now))
                .isInstanceOf(HabitException.class);

        HabitTemplate tpl =
                HabitTemplate.create(
                        "study-prep",
                        "Estudo",
                        "Bloco de estudo",
                        HabitFrequency.DAILY,
                        ProofPolicy.REQUIRED_WITH_ALTERNATIVE,
                        "Resumo textual de 1 frase",
                        false,
                        ownerId,
                        now);
        assertThat(tpl.code()).isEqualTo("STUDY-PREP");
        assertThat(tpl.createdBy()).isEqualTo(ownerId);
        assertThat(tpl.createdAt()).isEqualTo(now);
        assertThat(tpl.updatedAt()).isEqualTo(now);

        assertThatThrownBy(() ->
                        HabitGoal.create(
                                studentA,
                                tpl,
                                "a".repeat(141),
                                "America/Sao_Paulo",
                                LocalDate.of(2026, 12, 1),
                                null,
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitGoal.create(
                                studentA, tpl, null, " ", LocalDate.of(2026, 12, 1), null, now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitGoal.create(
                                studentA,
                                tpl,
                                null,
                                "Mars/Olympus",
                                LocalDate.of(2026, 12, 1),
                                null,
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        HabitGoal.create(
                                studentA,
                                tpl,
                                null,
                                "America/Sao_Paulo",
                                LocalDate.of(2026, 12, 10),
                                LocalDate.of(2026, 12, 5),
                                now))
                .isInstanceOf(HabitException.class);

        HabitGoal goal =
                HabitGoal.create(
                        studentA,
                        tpl,
                        " ",
                        "America/Sao_Paulo",
                        LocalDate.of(2026, 12, 10),
                        LocalDate.of(2026, 12, 20),
                        now);
        assertThat(goal.title()).isEqualTo("Estudo");
        assertThat(goal.isDateWithinGoalWindow(LocalDate.of(2026, 12, 9))).isFalse();
        assertThat(goal.isDateWithinGoalWindow(LocalDate.of(2026, 12, 15))).isTrue();
        assertThat(goal.isDateWithinGoalWindow(LocalDate.of(2026, 12, 21))).isFalse();
        goal.update("Estudo Manhã", "UTC", HabitGoalStatus.PAUSED, null, true, now.plusSeconds(10));
        assertThat(goal.endDate()).isNull();
        assertThat(goal.isDateWithinGoalWindow(LocalDate.of(2026, 12, 31))).isTrue();
        goal.update(null, null, null, LocalDate.of(2026, 12, 25), false, now.plusSeconds(20));
        assertThat(goal.endDate()).isEqualTo(LocalDate.of(2026, 12, 25));

        // Checkin proof policy & state transitions
        assertThatThrownBy(() ->
                        HabitCheckin.submit(
                                goal,
                                LocalDate.of(2026, 12, 15),
                                null,
                                null,
                                false,
                                false,
                                "sem prova",
                                false,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        HabitCheckin.submit(
                                goal,
                                LocalDate.of(2026, 12, 15),
                                null,
                                null,
                                false,
                                true,
                                "   ",
                                false,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HabitException.class);

        assertThatThrownBy(() ->
                        HabitCheckin.submit(
                                goal,
                                LocalDate.of(2026, 12, 15),
                                null,
                                null,
                                false,
                                true,
                                "x".repeat(501),
                                false,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HabitException.class);

        HabitCheckin submitted =
                HabitCheckin.submit(
                        goal,
                        LocalDate.of(2026, 12, 15),
                        null,
                        null,
                        false,
                        true,
                        "Li 10 páginas de anatomia",
                        false,
                        UUID.randomUUID(),
                        now);
        assertThat(submitted.status()).isEqualTo(CheckinStatus.SUBMITTED);
        assertThatThrownBy(() -> submitted.applyReviewDecision(ReviewDecision.REVOKE, now))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(() -> submitted.upholdAppeal(now))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        submitted.applyReviewDecision(ReviewDecision.APPROVE, now.plusSeconds(5));
        assertThat(submitted.status()).isEqualTo(CheckinStatus.APPROVED);
        assertThatThrownBy(() -> submitted.applyReviewDecision(ReviewDecision.APPROVE, now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() -> submitted.applyReviewDecision(ReviewDecision.REJECT, now))
                .isInstanceOf(HabitException.class);
        submitted.applyReviewDecision(ReviewDecision.REVOKE, now.plusSeconds(10));
        assertThat(submitted.status()).isEqualTo(CheckinStatus.REVOKED);
        submitted.upholdAppeal(now.plusSeconds(15));
        assertThat(submitted.status()).isEqualTo(CheckinStatus.APPROVED);

        // HabitReview validations
        assertThatThrownBy(() ->
                        new HabitReview(
                                UUID.randomUUID(),
                                submitted.id(),
                                coachA,
                                ReviewDecision.APPROVE,
                                " ",
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HabitException.class);
        assertThatThrownBy(() ->
                        new HabitReview(
                                UUID.randomUUID(),
                                submitted.id(),
                                coachA,
                                ReviewDecision.APPROVE,
                                "r".repeat(501),
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HabitException.class);

        // HabitAppeal validations
        UUID openKey = UUID.randomUUID();
        UUID resolveKey = UUID.randomUUID();
        HabitAppeal appeal =
                HabitAppeal.open(
                        submitted.id(),
                        UUID.randomUUID(),
                        studentA,
                        "Evidência real",
                        openKey,
                        now);
        assertThat(appeal.openIdempotencyKey()).isEqualTo(openKey);
        assertThatThrownBy(() ->
                        appeal.resolve(AppealStatus.OPEN, "invalido", coachA, resolveKey, now))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() -> appeal.resolve(AppealStatus.DENIED, " ", coachA, resolveKey, now))
                .isInstanceOf(HabitException.class);
        assertThat(appeal.resolve(AppealStatus.DENIED, "Mantida", coachA, resolveKey, now))
                .isTrue();
        assertThat(appeal.resolve(AppealStatus.DENIED, "Mantida", coachA, resolveKey, now))
                .isFalse();
        assertThatThrownBy(() ->
                        appeal.resolve(
                                AppealStatus.UPHELD, "Outra chave", coachA, UUID.randomUUID(), now))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void serviceLifecycleTemplatesGoalsCheckinsDuplicateHashReviewAclRevocationAndAppeals() {
        // Template auth & duplicate code
        assertThatThrownBy(() ->
                        service.createTemplate(
                                new HabitUseCase.CreateTemplateCommand(
                                        coachAActor,
                                        "T1",
                                        "T1",
                                        "Desc",
                                        HabitFrequency.DAILY,
                                        ProofPolicy.NONE,
                                        null,
                                        true,
                                        "t1")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThatThrownBy(() ->
                        service.createTemplate(
                                new HabitUseCase.CreateTemplateCommand(
                                        ownerNoMfaActor,
                                        "T1",
                                        "T1",
                                        "Desc",
                                        HabitFrequency.DAILY,
                                        ProofPolicy.NONE,
                                        null,
                                        true,
                                        "t1")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        HabitTemplate proofTemplate =
                service.createTemplate(
                        new HabitUseCase.CreateTemplateCommand(
                                ownerActor,
                                "DAILY_READING",
                                "Leitura diária",
                                "Ler 15 minutos por dia",
                                HabitFrequency.DAILY,
                                ProofPolicy.REQUIRED_WITH_ALTERNATIVE,
                                "Resumo de 1 frase do capítulo lido",
                                false,
                                "t-tpl-1"));
        HabitTemplate autoTemplate =
                service.createTemplate(
                        new HabitUseCase.CreateTemplateCommand(
                                ownerActor,
                                "AUTO_WATER",
                                "Água diária",
                                "Beber 2L",
                                HabitFrequency.DAILY,
                                ProofPolicy.NONE,
                                null,
                                true,
                                "t-tpl-2"));

        assertThatThrownBy(() ->
                        service.createTemplate(
                                new HabitUseCase.CreateTemplateCommand(
                                        ownerActor,
                                        "DAILY_READING",
                                        "Dup",
                                        "Dup",
                                        HabitFrequency.DAILY,
                                        ProofPolicy.NONE,
                                        null,
                                        true,
                                        "t-dup")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        assertThat(service.listTemplates()).hasSize(2);

        // Create & update goal
        assertThatThrownBy(() ->
                        service.createMyHabit(
                                new HabitUseCase.CreateHabitCommand(
                                        studentA,
                                        UUID.randomUUID(),
                                        null,
                                        "UTC",
                                        LocalDate.of(2026, 12, 1),
                                        null,
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        HabitGoal proofGoal =
                service.createMyHabit(
                        new HabitUseCase.CreateHabitCommand(
                                studentA,
                                proofTemplate.id(),
                                "Minha leitura",
                                "America/Sao_Paulo",
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2026, 12, 31),
                                "t-goal"));
        HabitGoal autoGoal =
                service.createMyHabit(
                        new HabitUseCase.CreateHabitCommand(
                                studentA,
                                autoTemplate.id(),
                                null,
                                "America/Sao_Paulo",
                                LocalDate.of(2026, 12, 1),
                                null,
                                "t-goal-2"));
        assertThat(service.listMyHabits(studentA)).hasSize(2);

        // Update BOLA, not found, stale version, success
        assertThatThrownBy(() ->
                        service.updateMyHabit(
                                new HabitUseCase.UpdateHabitCommand(
                                        studentA,
                                        UUID.randomUUID(),
                                        "X",
                                        null,
                                        null,
                                        null,
                                        false,
                                        0L,
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertThatThrownBy(() ->
                        service.updateMyHabit(
                                new HabitUseCase.UpdateHabitCommand(
                                        studentB,
                                        proofGoal.id(),
                                        "Hack",
                                        null,
                                        null,
                                        null,
                                        false,
                                        0L,
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.updateMyHabit(
                                new HabitUseCase.UpdateHabitCommand(
                                        studentA,
                                        proofGoal.id(),
                                        "Stale",
                                        null,
                                        null,
                                        null,
                                        false,
                                        99L,
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.STALE_VERSION);

        HabitGoal updatedGoal =
                service.updateMyHabit(
                        new HabitUseCase.UpdateHabitCommand(
                                studentA,
                                proofGoal.id(),
                                "Leitura Técnica",
                                "America/Sao_Paulo",
                                HabitGoalStatus.ACTIVE,
                                null,
                                false,
                                0L,
                                "t-upd"));
        assertThat(updatedGoal.version()).isEqualTo(1L);

        // Auto-approve check-in without media -> APPROVED + emits HabitApproved.v1
        UUID autoIdem = UUID.randomUUID();
        HabitCheckin autoCheckin =
                service.submitCheckin(
                        new HabitUseCase.SubmitCheckinCommand(
                                studentA,
                                autoGoal.id(),
                                null,
                                null,
                                false,
                                "2L ok",
                                autoIdem,
                                "t-auto"));
        assertThat(autoCheckin.status()).isEqualTo(CheckinStatus.APPROVED);
        assertThat(outbox).anyMatch(e -> e.type().equals("HabitApproved.v1"));
        // Idempotent replay
        assertThat(
                        service.submitCheckin(
                                        new HabitUseCase.SubmitCheckinCommand(
                                                studentA,
                                                autoGoal.id(),
                                                null,
                                                null,
                                                false,
                                                "2L ok",
                                                autoIdem,
                                                "t-auto"))
                                .id())
                .isEqualTo(autoCheckin.id());
        // Duplicate period with new key -> 409
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        autoGoal.id(),
                                        autoCheckin.localDate(),
                                        null,
                                        false,
                                        null,
                                        UUID.randomUUID(),
                                        "t-dup")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Validation errors on submitCheckin
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 12, 15),
                                        null,
                                        true,
                                        "ok",
                                        null,
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentB,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 12, 15),
                                        null,
                                        true,
                                        "ok",
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 11, 20),
                                        null,
                                        true,
                                        "fora janela",
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Media checks: missing, foreign, QUARANTINED, READY + duplicate SHA-256 signal
        UUID foreignAsset = UUID.randomUUID();
        UUID quarantinedAsset = UUID.randomUUID();
        UUID readyAsset1 = UUID.randomUUID();
        UUID readyAsset2 = UUID.randomUUID();
        mediaPort.put(new HabitMediaPort.MediaInfo(foreignAsset, studentB, "READY", "aaa"));
        mediaPort.put(
                new HabitMediaPort.MediaInfo(quarantinedAsset, studentA, "QUARANTINED", "bbb"));
        mediaPort.put(
                new HabitMediaPort.MediaInfo(readyAsset1, studentA, "READY", "same-sha256-hash"));
        mediaPort.put(
                new HabitMediaPort.MediaInfo(readyAsset2, studentA, "READY", "same-sha256-hash"));

        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 12, 15),
                                        UUID.randomUUID(),
                                        false,
                                        null,
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 12, 15),
                                        foreignAsset,
                                        false,
                                        null,
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 12, 15),
                                        quarantinedAsset,
                                        false,
                                        null,
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        HabitCheckin firstMediaCheckin =
                service.submitCheckin(
                        new HabitUseCase.SubmitCheckinCommand(
                                studentA,
                                proofGoal.id(),
                                LocalDate.of(2026, 12, 15),
                                readyAsset1,
                                false,
                                "Dia 1",
                                UUID.randomUUID(),
                                "t-m1"));
        assertThat(firstMediaCheckin.duplicateHashSignal()).isFalse();
        assertThat(firstMediaCheckin.status()).isEqualTo(CheckinStatus.SUBMITTED);

        clock.advanceSeconds(60);
        HabitCheckin dupHashCheckin =
                service.submitCheckin(
                        new HabitUseCase.SubmitCheckinCommand(
                                studentA,
                                proofGoal.id(),
                                LocalDate.of(2026, 12, 16),
                                readyAsset2,
                                false,
                                "Dia 2",
                                UUID.randomUUID(),
                                "t-m2"));
        assertThat(dupHashCheckin.duplicateHashSignal()).isTrue();
        assertThat(dupHashCheckin.status()).isEqualTo(CheckinStatus.SUBMITTED);

        // Pagination + cursor validation
        HabitUseCase.CheckinPageResult page1 =
                service.listMyCheckins(
                        new HabitUseCase.ListMyCheckinsQuery(studentA, proofGoal.id(), null, 1));
        assertThat(page1.items()).hasSize(1);
        assertThat(page1.hasMore()).isTrue();
        HabitUseCase.CheckinPageResult page2 =
                service.listMyCheckins(
                        new HabitUseCase.ListMyCheckinsQuery(
                                studentA, proofGoal.id(), page1.nextCursor(), 0));
        assertThat(page2.items()).hasSize(1);
        assertThatThrownBy(() ->
                        service.listMyCheckins(
                                new HabitUseCase.ListMyCheckinsQuery(
                                        studentA, null, "not-valid-base64!", 10)))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        // Review queue authorization & ACL grant
        assertThatThrownBy(() ->
                        service.listReviewQueue(
                                new HabitUseCase.ListReviewQueueQuery(
                                        studentActor, null, null, 20)))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.listReviewQueue(
                                new HabitUseCase.ListReviewQueueQuery(
                                        ownerNoMfaActor, null, null, 20)))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        assertThat(
                        service.listReviewQueue(
                                        new HabitUseCase.ListReviewQueueQuery(
                                                coachBActor, null, null, 20))
                                .items())
                .isEmpty();
        HabitUseCase.CheckinPageResult coachAQueue =
                service.listReviewQueue(
                        new HabitUseCase.ListReviewQueueQuery(coachAActor, null, null, 20));
        assertThat(coachAQueue.items()).hasSize(2);
        assertThat(mediaPort.grants).contains(readyAsset1 + ":" + coachA);

        // Unlinked coach cannot review
        assertThatThrownBy(() ->
                        service.reviewCheckin(
                                new HabitUseCase.ReviewCheckinCommand(
                                        coachBActor,
                                        firstMediaCheckin.id(),
                                        ReviewDecision.APPROVE,
                                        "Hack",
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Linked coach approves -> idempotent replay -> revokes
        UUID approveKey = UUID.randomUUID();
        HabitUseCase.ReviewResult approved =
                service.reviewCheckin(
                        new HabitUseCase.ReviewCheckinCommand(
                                coachAActor,
                                firstMediaCheckin.id(),
                                ReviewDecision.APPROVE,
                                "Evidência legítima",
                                approveKey,
                                "t-rev-1"));
        assertThat(approved.checkin().status()).isEqualTo(CheckinStatus.APPROVED);
        HabitUseCase.ReviewResult replayApproved =
                service.reviewCheckin(
                        new HabitUseCase.ReviewCheckinCommand(
                                coachAActor,
                                firstMediaCheckin.id(),
                                ReviewDecision.APPROVE,
                                "Evidência legítima",
                                approveKey,
                                "t-rev-1"));
        assertThat(replayApproved.review().id()).isEqualTo(approved.review().id());

        // Reject second check-in
        service.reviewCheckin(
                new HabitUseCase.ReviewCheckinCommand(
                        coachAActor,
                        dupHashCheckin.id(),
                        ReviewDecision.REJECT,
                        "Imagem repetida sem contexto",
                        UUID.randomUUID(),
                        "t-rej"));
        assertThat(outbox).anyMatch(e -> e.type().equals("HabitRejected.v1"));

        // Revoke first check-in
        service.reviewCheckin(
                new HabitUseCase.ReviewCheckinCommand(
                        ownerActor,
                        firstMediaCheckin.id(),
                        ReviewDecision.REVOKE,
                        "Foto antiga reaproveitada",
                        UUID.randomUUID(),
                        "t-revk"));
        assertThat(outbox).anyMatch(e -> e.type().equals("HabitRevoked.v1"));

        // Appeals: BOLA, idempotency, single open appeal, resolve DENIED and UPHELD
        assertThatThrownBy(() ->
                        service.openAppeal(
                                new HabitUseCase.OpenAppealCommand(
                                        studentB,
                                        firstMediaCheckin.id(),
                                        "Hack",
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.openAppeal(
                                new HabitUseCase.OpenAppealCommand(
                                        studentA,
                                        autoCheckin.id(),
                                        "Já aprovado",
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        UUID openAppealKey = UUID.randomUUID();
        HabitAppeal appeal1 =
                service.openAppeal(
                        new HabitUseCase.OpenAppealCommand(
                                studentA,
                                firstMediaCheckin.id(),
                                "Foi uma nova foto no mesmo caderno",
                                openAppealKey,
                                "t-ap-1"));
        assertThat(
                        service.openAppeal(
                                        new HabitUseCase.OpenAppealCommand(
                                                studentA,
                                                firstMediaCheckin.id(),
                                                "Foi uma nova foto no mesmo caderno",
                                                openAppealKey,
                                                "t-ap-1"))
                                .id())
                .isEqualTo(appeal1.id());
        assertThatThrownBy(() ->
                        service.openAppeal(
                                new HabitUseCase.OpenAppealCommand(
                                        studentA,
                                        firstMediaCheckin.id(),
                                        "Segundo recurso simultâneo",
                                        UUID.randomUUID(),
                                        "t-ap-dup")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Unlinked coach cannot resolve appeal
        assertThatThrownBy(() ->
                        service.resolveAppeal(
                                new HabitUseCase.ResolveAppealCommand(
                                        coachBActor,
                                        appeal1.id(),
                                        AppealStatus.UPHELD,
                                        "ok",
                                        UUID.randomUUID(),
                                        "t")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        UUID resolveKey = UUID.randomUUID();
        HabitUseCase.ResolveAppealResult upheld =
                service.resolveAppeal(
                        new HabitUseCase.ResolveAppealCommand(
                                coachAActor,
                                appeal1.id(),
                                AppealStatus.UPHELD,
                                "Confirmado com aluno",
                                resolveKey,
                                "t-res-1"));
        assertThat(upheld.appeal().status()).isEqualTo(AppealStatus.UPHELD);
        assertThat(upheld.checkin().status()).isEqualTo(CheckinStatus.APPROVED);
        assertThat(outbox).anyMatch(e -> e.type().equals("HabitAppealResolved.v1"));
        // Idempotent resolve replay
        assertThat(
                        service.resolveAppeal(
                                        new HabitUseCase.ResolveAppealCommand(
                                                coachAActor,
                                                appeal1.id(),
                                                AppealStatus.UPHELD,
                                                "Confirmado com aluno",
                                                resolveKey,
                                                "t-res-1"))
                                .appeal()
                                .status())
                .isEqualTo(AppealStatus.UPHELD);

        // Open and DENY appeal on rejected checkin
        HabitAppeal appeal2 =
                service.openAppeal(
                        new HabitUseCase.OpenAppealCommand(
                                studentA,
                                dupHashCheckin.id(),
                                "Recurso 2",
                                UUID.randomUUID(),
                                "t-ap-2"));
        HabitUseCase.ResolveAppealResult denied =
                service.resolveAppeal(
                        new HabitUseCase.ResolveAppealCommand(
                                ownerActor,
                                appeal2.id(),
                                AppealStatus.DENIED,
                                "Foto repetida confirmada",
                                UUID.randomUUID(),
                                "t-res-2"));
        assertThat(denied.appeal().status()).isEqualTo(AppealStatus.DENIED);
        assertThat(denied.checkin().status()).isEqualTo(CheckinStatus.REJECTED);

        // Pausing goal blocks new check-ins
        service.updateMyHabit(
                new HabitUseCase.UpdateHabitCommand(
                        studentA,
                        proofGoal.id(),
                        null,
                        null,
                        HabitGoalStatus.PAUSED,
                        null,
                        false,
                        1L,
                        "t-pause"));
        assertThatThrownBy(() ->
                        service.submitCheckin(
                                new HabitUseCase.SubmitCheckinCommand(
                                        studentA,
                                        proofGoal.id(),
                                        LocalDate.of(2026, 12, 17),
                                        null,
                                        true,
                                        "texto",
                                        UUID.randomUUID(),
                                        "t-paused")))
                .isInstanceOf(HabitException.class)
                .extracting(e -> ((HabitException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
    }

    private static final class MutableTimeProvider implements TimeProvider {
        private Instant current;

        private MutableTimeProvider(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            current = current.plusSeconds(seconds);
        }

        @Override
        public Instant now() {
            return current;
        }
    }

    private static final class InMemoryTemplateRepo implements HabitTemplateRepository {
        private final Map<UUID, HabitTemplate> store = new HashMap<>();

        @Override
        public List<HabitTemplate> findActive() {
            return store.values().stream()
                    .filter(HabitTemplate::active)
                    .sorted(Comparator.comparing(HabitTemplate::code))
                    .toList();
        }

        @Override
        public Optional<HabitTemplate> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existsByCode(String code) {
            return store.values().stream().anyMatch(t -> t.code().equals(code));
        }

        @Override
        public HabitTemplate insert(HabitTemplate template) {
            store.put(template.id(), template);
            return template;
        }
    }

    private static final class InMemoryGoalRepo implements HabitGoalRepository {
        private final Map<UUID, HabitGoal> store = new HashMap<>();

        @Override
        public Optional<HabitGoal> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<HabitGoal> findByStudentId(UUID studentId) {
            return store.values().stream().filter(g -> g.studentId().equals(studentId)).toList();
        }

        @Override
        public HabitGoal insert(HabitGoal goal) {
            store.put(goal.id(), goal);
            return goal;
        }

        @Override
        public HabitGoal updateCheckingVersion(HabitGoal goal, long expectedVersion) {
            goal.setVersion(expectedVersion + 1);
            store.put(goal.id(), goal);
            return goal;
        }
    }

    private final class InMemoryCheckinRepo implements HabitCheckinRepository {
        private final Map<UUID, HabitCheckin> store = new HashMap<>();

        @Override
        public Optional<HabitCheckin> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<HabitCheckin> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public Optional<HabitCheckin> findByStudentAndIdempotencyKey(
                UUID studentId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(c ->
                            c.studentId().equals(studentId)
                                    && idempotencyKey.equals(c.idempotencyKey()))
                    .findFirst();
        }

        @Override
        public Optional<HabitCheckin> findByGoalAndPeriodKey(UUID goalId, String periodKey) {
            return store.values().stream()
                    .filter(c -> c.goalId().equals(goalId) && c.periodKey().equals(periodKey))
                    .findFirst();
        }

        @Override
        public boolean existsPreviousHashForStudent(UUID studentId, String sha256) {
            return store.values().stream()
                    .anyMatch(
                            c -> c.studentId().equals(studentId) && sha256.equals(c.assetSha256()));
        }

        @Override
        public List<HabitCheckin> findByStudentPage(
                UUID studentId,
                UUID goalId,
                Instant cursorSubmittedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(c -> c.studentId().equals(studentId))
                    .filter(c -> goalId == null || c.goalId().equals(goalId))
                    .filter(c ->
                            cursorSubmittedAt == null
                                    || c.submittedAt().isBefore(cursorSubmittedAt)
                                    || (c.submittedAt().equals(cursorSubmittedAt)
                                            && c.id().compareTo(cursorId) < 0))
                    .sorted(
                            Comparator.comparing(HabitCheckin::submittedAt)
                                    .reversed()
                                    .thenComparing(HabitCheckin::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public List<HabitCheckin> findReviewQueuePage(
                CheckinStatus status,
                UUID coachFilterId,
                Instant now,
                Instant cursorSubmittedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(c -> c.status() == status)
                    .filter(c ->
                            coachFilterId == null
                                    || accessPort.hasActiveCoachLink(
                                            coachFilterId, c.studentId(), now))
                    .sorted(Comparator.comparing(HabitCheckin::submittedAt))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public HabitCheckin insert(HabitCheckin checkin) {
            store.put(checkin.id(), checkin);
            return checkin;
        }

        @Override
        public HabitCheckin update(HabitCheckin checkin) {
            checkin.setVersion(checkin.version() + 1);
            store.put(checkin.id(), checkin);
            return checkin;
        }
    }

    private static final class InMemoryReviewRepo implements HabitReviewRepository {
        private final List<HabitReview> list = new ArrayList<>();

        @Override
        public List<HabitReview> findByCheckinId(UUID checkinId) {
            return list.stream().filter(r -> r.checkinId().equals(checkinId)).toList();
        }

        @Override
        public Optional<HabitReview> findLatestByCheckinId(UUID checkinId) {
            return list.stream()
                    .filter(r -> r.checkinId().equals(checkinId))
                    .max(Comparator.comparing(HabitReview::createdAt));
        }

        @Override
        public Optional<HabitReview> findByCheckinAndIdempotencyKey(
                UUID checkinId, UUID idempotencyKey) {
            return list.stream()
                    .filter(r ->
                            r.checkinId().equals(checkinId)
                                    && r.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public HabitReview insert(HabitReview review) {
            list.add(review);
            return review;
        }
    }

    private static final class InMemoryAppealRepo implements HabitAppealRepository {
        private final Map<UUID, HabitAppeal> store = new HashMap<>();

        @Override
        public Optional<HabitAppeal> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<HabitAppeal> findByCheckinAndOpenIdempotencyKey(
                UUID checkinId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(a ->
                            a.checkinId().equals(checkinId)
                                    && a.openIdempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public boolean existsOpenAppealForCheckin(UUID checkinId) {
            return store.values().stream()
                    .anyMatch(a ->
                            a.checkinId().equals(checkinId) && a.status() == AppealStatus.OPEN);
        }

        @Override
        public HabitAppeal insert(HabitAppeal appeal) {
            store.put(appeal.id(), appeal);
            return appeal;
        }

        @Override
        public HabitAppeal update(HabitAppeal appeal) {
            store.put(appeal.id(), appeal);
            return appeal;
        }
    }

    private static final class InMemoryMediaPort implements HabitMediaPort {
        private final Map<UUID, MediaInfo> assets = new HashMap<>();
        final Set<String> grants = new HashSet<>();

        void put(MediaInfo info) {
            assets.put(info.id(), info);
        }

        @Override
        public Optional<MediaInfo> findById(UUID assetId) {
            return Optional.ofNullable(assets.get(assetId));
        }

        @Override
        public void grantReviewerReadAccess(
                UUID assetId, UUID reviewerId, UUID grantedBy, Instant now) {
            grants.add(assetId + ":" + reviewerId);
        }
    }

    private static final class InMemoryAccessPort implements HabitAccessPort {
        private final Set<String> links = new HashSet<>();

        void link(UUID coachId, UUID studentId) {
            links.add(coachId + ":" + studentId);
        }

        @Override
        public boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now) {
            return links.contains(coachId + ":" + studentId);
        }
    }
}
