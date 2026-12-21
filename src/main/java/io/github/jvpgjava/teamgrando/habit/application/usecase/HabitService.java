package io.github.jvpgjava.teamgrando.habit.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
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
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import io.github.jvpgjava.teamgrando.habit.domain.model.AppealStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitAppeal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitCheckin;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoalStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitReview;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitTemplate;
import io.github.jvpgjava.teamgrando.habit.domain.model.ReviewDecision;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class HabitService implements HabitUseCase {

    private final HabitTemplateRepository templateRepository;
    private final HabitGoalRepository goalRepository;
    private final HabitCheckinRepository checkinRepository;
    private final HabitReviewRepository reviewRepository;
    private final HabitAppealRepository appealRepository;
    private final HabitMediaPort mediaPort;
    private final HabitAccessPort accessPort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public HabitService(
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
        this.templateRepository = templateRepository;
        this.goalRepository = goalRepository;
        this.checkinRepository = checkinRepository;
        this.reviewRepository = reviewRepository;
        this.appealRepository = appealRepository;
        this.mediaPort = mediaPort;
        this.accessPort = accessPort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public List<HabitTemplate> listTemplates() {
        return templateRepository.findActive();
    }

    @Override
    public HabitTemplate createTemplate(CreateTemplateCommand command) {
        requireOwnerWithMfa(command.actor());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            HabitTemplate template =
                    HabitTemplate.create(
                            command.code(),
                            command.title(),
                            command.description(),
                            command.frequency(),
                            command.proofPolicy(),
                            command.accessibleAlternative(),
                            command.autoApprove(),
                            command.actor().actorId(),
                            now);
            if (templateRepository.existsByCode(template.code())) {
                throw new HabitException(
                        ErrorCode.CONFLICT, "Já existe um template de hábito com este código.");
            }
            HabitTemplate saved = templateRepository.insert(template);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "HABIT_TEMPLATE_CREATED",
                            "HABIT_TEMPLATE",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.code(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public List<HabitGoal> listMyHabits(UUID studentId) {
        return goalRepository.findByStudentId(studentId);
    }

    @Override
    public HabitGoal createMyHabit(CreateHabitCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            HabitTemplate template =
                    templateRepository
                            .findById(command.templateId())
                            .filter(HabitTemplate::active)
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Template de hábito não encontrado ou inativo."));
            LocalDate startDate =
                    command.startDate() != null ? command.startDate() : LocalDate.now();
            HabitGoal goal =
                    HabitGoal.create(
                            command.studentId(),
                            template,
                            command.title(),
                            command.timezone(),
                            startDate,
                            command.endDate(),
                            now);
            return goalRepository.insert(goal);
        });
    }

    @Override
    public HabitGoal updateMyHabit(UpdateHabitCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            HabitGoal goal =
                    goalRepository
                            .findById(command.habitId())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Meta de hábito não encontrada."));
            if (!goal.studentId().equals(command.studentId())) {
                throw new HabitException(
                        ErrorCode.FORBIDDEN, "Você não possui permissão para editar este hábito.");
            }
            if (goal.version() != command.expectedVersion()) {
                throw new HabitException(
                        ErrorCode.STALE_VERSION,
                        "Versão do hábito desatualizada. Recarregue antes de salvar.");
            }
            goal.update(
                    command.title(),
                    command.timezone(),
                    command.status(),
                    command.endDate(),
                    command.clearEndDate(),
                    now);
            return goalRepository.updateCheckingVersion(goal, command.expectedVersion());
        });
    }

    @Override
    public HabitCheckin submitCheckin(SubmitCheckinCommand command) {
        if (command.idempotencyKey() == null) {
            throw new HabitException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para registrar check-in.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Optional<HabitCheckin> existingByIdem =
                    checkinRepository.findByStudentAndIdempotencyKey(
                            command.studentId(), command.idempotencyKey());
            if (existingByIdem.isPresent()) {
                return existingByIdem.get();
            }

            HabitGoal goal =
                    goalRepository
                            .findById(command.goalId())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Meta de hábito não encontrada."));
            if (!goal.studentId().equals(command.studentId())) {
                throw new HabitException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para registrar check-in neste hábito.");
            }
            if (goal.status() != HabitGoalStatus.ACTIVE) {
                throw new HabitException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Hábito pausado ou arquivado não aceita novos check-ins.");
            }

            LocalDate localDate =
                    command.localDate() != null
                            ? command.localDate()
                            : now.atZone(goal.zoneId()).toLocalDate();
            if (!goal.isDateWithinGoalWindow(localDate)) {
                throw new HabitException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Data do check-in está fora da janela de vigência da meta.");
            }

            String periodKey = goal.frequency().periodKey(localDate);
            if (checkinRepository.findByGoalAndPeriodKey(goal.id(), periodKey).isPresent()) {
                throw new HabitException(
                        ErrorCode.CONFLICT,
                        "Já existe check-in registrado para este hábito no período "
                                + periodKey
                                + ".");
            }

            String sha256 = null;
            boolean duplicateHashSignal = false;
            if (command.assetId() != null) {
                HabitMediaPort.MediaInfo media =
                        mediaPort
                                .findById(command.assetId())
                                .orElseThrow(() ->
                                        new HabitException(
                                                ErrorCode.UNPROCESSABLE_ENTITY,
                                                "Evidência de mídia informada não encontrada."));
                if (!media.ownerId().equals(command.studentId())) {
                    throw new HabitException(
                            ErrorCode.FORBIDDEN,
                            "Evidência anexada deve pertencer ao titular do check-in.");
                }
                if (!media.isReady()) {
                    throw new HabitException(
                            ErrorCode.UNPROCESSABLE_ENTITY,
                            "Somente mídias verificadas (READY) podem ser anexadas como"
                                    + " evidência.");
                }
                sha256 = media.sha256();
                if (sha256 != null && !sha256.isBlank()) {
                    duplicateHashSignal =
                            checkinRepository.existsPreviousHashForStudent(
                                    command.studentId(), sha256);
                }
            }

            boolean autoApprove =
                    templateRepository
                            .findById(goal.templateId())
                            .map(HabitTemplate::autoApprove)
                            .orElse(false);

            HabitCheckin checkin =
                    HabitCheckin.submit(
                            goal,
                            localDate,
                            command.assetId(),
                            sha256,
                            duplicateHashSignal,
                            command.usedAccessibleAlternative(),
                            command.note(),
                            autoApprove,
                            command.idempotencyKey(),
                            now);
            HabitCheckin saved = checkinRepository.insert(checkin);

            if (saved.status() == CheckinStatus.APPROVED) {
                publishHabitApproved(saved, saved.id().toString(), now, command.traceId());
            }
            return saved;
        });
    }

    @Override
    public CheckinPageResult listMyCheckins(ListMyCheckinsQuery query) {
        int limit = normalizeLimit(query.limit());
        DecodedCursor cursor = decodeCursor(query.cursor());
        List<HabitCheckin> fetched =
                checkinRepository.findByStudentPage(
                        query.studentId(),
                        query.goalId(),
                        cursor != null ? cursor.ts() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        return toPageResult(fetched, limit);
    }

    @Override
    public CheckinPageResult listReviewQueue(ListReviewQueueQuery query) {
        requireReviewer(query.actor());
        Instant now = timeProvider.now();
        int limit = normalizeLimit(query.limit());
        DecodedCursor cursor = decodeCursor(query.cursor());
        UUID coachFilter = isOwner(query.actor()) ? null : query.actor().actorId();
        CheckinStatus statusFilter =
                query.status() != null ? query.status() : CheckinStatus.SUBMITTED;

        List<HabitCheckin> fetched =
                checkinRepository.findReviewQueuePage(
                        statusFilter,
                        coachFilter,
                        now,
                        cursor != null ? cursor.ts() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        CheckinPageResult page = toPageResult(fetched, limit);
        for (HabitCheckin item : page.items()) {
            if (item.assetId() != null) {
                mediaPort.grantReviewerReadAccess(
                        item.assetId(), query.actor().actorId(), query.actor().actorId(), now);
            }
        }
        return page;
    }

    @Override
    public ReviewResult reviewCheckin(ReviewCheckinCommand command) {
        requireReviewer(command.actor());
        if (command.idempotencyKey() == null) {
            throw new HabitException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para revisão de check-in.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            HabitCheckin checkin =
                    checkinRepository
                            .findByIdForUpdate(command.checkinId())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Check-in não encontrado."));
            if (!isOwner(command.actor())
                    && !accessPort.hasActiveCoachLink(
                            command.actor().actorId(), checkin.studentId(), now)) {
                throw new HabitException(
                        ErrorCode.FORBIDDEN,
                        "Revisor sem vínculo ativo não pode analisar check-in deste aluno.");
            }

            Optional<HabitReview> existingReview =
                    reviewRepository.findByCheckinAndIdempotencyKey(
                            checkin.id(), command.idempotencyKey());
            if (existingReview.isPresent()) {
                return new ReviewResult(checkin, existingReview.get());
            }

            if (checkin.assetId() != null) {
                mediaPort.grantReviewerReadAccess(
                        checkin.assetId(),
                        command.actor().actorId(),
                        command.actor().actorId(),
                        now);
            }

            HabitReview review =
                    new HabitReview(
                            UUID.randomUUID(),
                            checkin.id(),
                            command.actor().actorId(),
                            command.decision(),
                            command.reason(),
                            command.idempotencyKey(),
                            now);
            checkin.applyReviewDecision(command.decision(), now);
            HabitCheckin updatedCheckin = checkinRepository.update(checkin);
            HabitReview savedReview = reviewRepository.insert(review);

            if (command.decision() == ReviewDecision.APPROVE) {
                publishHabitApproved(
                        updatedCheckin, savedReview.id().toString(), now, command.traceId());
            } else if (command.decision() == ReviewDecision.REJECT) {
                outboxPublisher.publish(
                        new DomainEventEnvelope(
                                UUID.randomUUID(),
                                "HabitRejected.v1",
                                1,
                                updatedCheckin.id(),
                                now,
                                command.traceId(),
                                Map.of(
                                        "checkinId", updatedCheckin.id().toString(),
                                        "reviewId", savedReview.id().toString(),
                                        "studentId", updatedCheckin.studentId().toString())));
            } else if (command.decision() == ReviewDecision.REVOKE) {
                outboxPublisher.publish(
                        new DomainEventEnvelope(
                                UUID.randomUUID(),
                                "HabitRevoked.v1",
                                1,
                                updatedCheckin.id(),
                                now,
                                command.traceId(),
                                Map.of(
                                        "checkinId", updatedCheckin.id().toString(),
                                        "reviewId", savedReview.id().toString(),
                                        "studentId", updatedCheckin.studentId().toString(),
                                        "reviewerId", command.actor().actorId().toString())));
            }

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "HABIT_CHECKIN_" + command.decision().name(),
                            "HABIT_CHECKIN",
                            updatedCheckin.id().toString(),
                            AuditOutcome.SUCCESS,
                            "review=" + savedReview.id(),
                            command.traceId()));
            return new ReviewResult(updatedCheckin, savedReview);
        });
    }

    @Override
    public HabitAppeal openAppeal(OpenAppealCommand command) {
        if (command.idempotencyKey() == null) {
            throw new HabitException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para abrir recurso.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            HabitCheckin checkin =
                    checkinRepository
                            .findByIdForUpdate(command.checkinId())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Check-in não encontrado."));
            if (!checkin.studentId().equals(command.studentId())) {
                throw new HabitException(
                        ErrorCode.FORBIDDEN, "Somente o titular do check-in pode abrir recurso.");
            }

            Optional<HabitAppeal> existingByIdem =
                    appealRepository.findByCheckinAndOpenIdempotencyKey(
                            checkin.id(), command.idempotencyKey());
            if (existingByIdem.isPresent()) {
                return existingByIdem.get();
            }

            if (checkin.status() != CheckinStatus.REJECTED
                    && checkin.status() != CheckinStatus.REVOKED) {
                throw new HabitException(
                        ErrorCode.CONFLICT,
                        "Recurso só pode ser aberto para check-ins rejeitados ou revogados.");
            }
            if (appealRepository.existsOpenAppealForCheckin(checkin.id())) {
                throw new HabitException(
                        ErrorCode.CONFLICT, "Já existe um recurso aberto para este check-in.");
            }

            HabitReview latestReview =
                    reviewRepository
                            .findLatestByCheckinId(checkin.id())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.CONFLICT,
                                            "Nenhuma revisão encontrada para contestação."));

            HabitAppeal appeal =
                    HabitAppeal.open(
                            checkin.id(),
                            latestReview.id(),
                            command.studentId(),
                            command.reason(),
                            command.idempotencyKey(),
                            now);
            HabitAppeal saved = appealRepository.insert(appeal);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "HABIT_APPEAL_OPENED",
                            "HABIT_APPEAL",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "checkin=" + checkin.id(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public ResolveAppealResult resolveAppeal(ResolveAppealCommand command) {
        requireReviewer(command.actor());
        if (command.idempotencyKey() == null) {
            throw new HabitException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para decidir recurso.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            HabitAppeal appeal =
                    appealRepository
                            .findById(command.appealId())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Recurso não encontrado."));
            HabitCheckin checkin =
                    checkinRepository
                            .findByIdForUpdate(appeal.checkinId())
                            .orElseThrow(() ->
                                    new HabitException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Check-in do recurso não encontrado."));

            if (!isOwner(command.actor())
                    && !accessPort.hasActiveCoachLink(
                            command.actor().actorId(), checkin.studentId(), now)) {
                throw new HabitException(
                        ErrorCode.FORBIDDEN,
                        "Revisor sem vínculo ativo não pode decidir recurso deste aluno.");
            }

            boolean transitioned =
                    appeal.resolve(
                            command.decision(),
                            command.resolutionReason(),
                            command.actor().actorId(),
                            command.idempotencyKey(),
                            now);
            if (!transitioned) {
                return new ResolveAppealResult(appeal, checkin);
            }

            HabitAppeal updatedAppeal = appealRepository.update(appeal);
            HabitCheckin updatedCheckin = checkin;
            if (command.decision() == AppealStatus.UPHELD) {
                checkin.upholdAppeal(now);
                updatedCheckin = checkinRepository.update(checkin);
                publishHabitApproved(
                        updatedCheckin, updatedAppeal.id().toString(), now, command.traceId());
            }

            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "HabitAppealResolved.v1",
                            1,
                            updatedAppeal.id(),
                            now,
                            command.traceId(),
                            Map.of(
                                    "appealId", updatedAppeal.id().toString(),
                                    "checkinId", updatedCheckin.id().toString(),
                                    "studentId", updatedCheckin.studentId().toString(),
                                    "decision", command.decision().name())));

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "HABIT_APPEAL_" + command.decision().name(),
                            "HABIT_APPEAL",
                            updatedAppeal.id().toString(),
                            AuditOutcome.SUCCESS,
                            "checkin=" + updatedCheckin.id(),
                            command.traceId()));
            return new ResolveAppealResult(updatedAppeal, updatedCheckin);
        });
    }

    private void publishHabitApproved(
            HabitCheckin checkin, String reviewRefId, Instant now, String traceId) {
        outboxPublisher.publish(
                new DomainEventEnvelope(
                        UUID.randomUUID(),
                        "HabitApproved.v1",
                        1,
                        checkin.id(),
                        now,
                        traceId != null ? traceId : "habit",
                        Map.of(
                                "checkinId", checkin.id().toString(),
                                "reviewId", reviewRefId,
                                "studentId", checkin.studentId().toString(),
                                "occurredAt", checkin.submittedAt().toString())));
    }

    private static boolean isOwner(Actor actor) {
        return actor != null && actor.roles() != null && actor.roles().contains("OWNER");
    }

    private static boolean isCoach(Actor actor) {
        return actor != null && actor.roles() != null && actor.roles().contains("COACH");
    }

    private static void requireOwnerWithMfa(Actor actor) {
        if (!isOwner(actor)) {
            throw new HabitException(
                    ErrorCode.FORBIDDEN,
                    "Operação administrativa de hábitos restrita a OWNER autorizado.");
        }
        if (actor.mfaEnrollmentRequired()) {
            throw new HabitException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para esta operação.");
        }
    }

    private static void requireReviewer(Actor actor) {
        if (!isOwner(actor) && !isCoach(actor)) {
            throw new HabitException(
                    ErrorCode.FORBIDDEN,
                    "Operação de revisão permitida apenas para treinadores vinculados ou"
                            + " proprietários.");
        }
        if (isOwner(actor) && actor.mfaEnrollmentRequired()) {
            throw new HabitException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para revisão.");
        }
    }

    private static int normalizeLimit(int requested) {
        if (requested < 1) {
            return 20;
        }
        return Math.min(requested, 100);
    }

    private static CheckinPageResult toPageResult(List<HabitCheckin> fetched, int limit) {
        boolean hasMore = fetched.size() > limit;
        List<HabitCheckin> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore ? encodeCursor(page.getLast().submittedAt(), page.getLast().id()) : null;
        return new CheckinPageResult(List.copyOf(page), nextCursor, hasMore);
    }

    private static String encodeCursor(Instant ts, UUID id) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((ts.toString() + "|" + id).getBytes(StandardCharsets.UTF_8));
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
            throw new HabitException(ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record DecodedCursor(Instant ts, UUID id) {}
}
