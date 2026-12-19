package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AdminIdentityUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.InvitationRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.Invitation;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public final class AdminIdentityService implements AdminIdentityUseCase {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private final AccountRepository accountRepository;
    private final CoachAssignmentRepository coachAssignmentRepository;
    private final InvitationRepository invitationRepository;
    private final AuthSessionRepository sessionRepository;
    private final MfaRepository mfaRepository;
    private final IdentityAuditRepository auditRepository;
    private final TokenCryptoPort tokenCrypto;
    private final IdentityNotificationPort notificationPort;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final IdentityPolicySettings settings;

    public AdminIdentityService(
            AccountRepository accountRepository,
            CoachAssignmentRepository coachAssignmentRepository,
            InvitationRepository invitationRepository,
            AuthSessionRepository sessionRepository,
            MfaRepository mfaRepository,
            IdentityAuditRepository auditRepository,
            TokenCryptoPort tokenCrypto,
            IdentityNotificationPort notificationPort,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        this.accountRepository = accountRepository;
        this.coachAssignmentRepository = coachAssignmentRepository;
        this.invitationRepository = invitationRepository;
        this.sessionRepository = sessionRepository;
        this.mfaRepository = mfaRepository;
        this.auditRepository = auditRepository;
        this.tokenCrypto = tokenCrypto;
        this.notificationPort = notificationPort;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
    }

    @Override
    public StudentPageResult listStudents(ListStudentsQuery query) {
        Account actor = loadActiveActor(query.actorId());
        int effectiveLimit = normalizeLimit(query.limit());
        CursorKey cursor = decodeCursor(query.cursor());
        Instant now = timeProvider.now();

        List<Account> fetched;
        if (actor.isOwner()) {
            requireOwnerMfaActive(actor);
            fetched =
                    accountRepository.findStudentsPage(
                            cursor != null ? cursor.createdAt() : null,
                            cursor != null ? cursor.id() : null,
                            effectiveLimit + 1);
        } else if (actor.hasRole(Role.COACH)) {
            fetched =
                    accountRepository.findStudentsForCoachPage(
                            actor.id(),
                            now,
                            cursor != null ? cursor.createdAt() : null,
                            cursor != null ? cursor.id() : null,
                            effectiveLimit + 1);
        } else {
            throw new IdentityException(
                    ErrorCode.FORBIDDEN, "Acesso restrito a proprietários e treinadores.");
        }

        boolean hasMore = fetched.size() > effectiveLimit;
        List<Account> pageAccounts = hasMore ? fetched.subList(0, effectiveLimit) : fetched;
        List<StudentSummary> items =
                pageAccounts.stream().map(AdminIdentityService::toStudentSummary).toList();
        String nextCursor =
                hasMore && !pageAccounts.isEmpty() ? encodeCursor(pageAccounts.getLast()) : null;
        return new StudentPageResult(items, nextCursor, hasMore);
    }

    @Override
    public StudentSummary getStudent(UUID actorId, UUID studentId) {
        Account actor = loadActiveActor(actorId);
        Instant now = timeProvider.now();

        if (actor.isOwner()) {
            requireOwnerMfaActive(actor);
        } else if (actor.hasRole(Role.COACH)) {
            if (!coachAssignmentRepository.hasActiveAssignment(actor.id(), studentId, now)) {
                throw new IdentityException(ErrorCode.RESOURCE_NOT_FOUND, "Aluno não encontrado.");
            }
        } else {
            throw new IdentityException(
                    ErrorCode.FORBIDDEN, "Você não possui permissão para consultar alunos.");
        }

        Account student =
                accountRepository
                        .findById(studentId)
                        .filter(account -> account.hasRole(Role.STUDENT))
                        .orElseThrow(() ->
                                new IdentityException(
                                        ErrorCode.RESOURCE_NOT_FOUND, "Aluno não encontrado."));
        return toStudentSummary(student);
    }

    @Override
    public StudentSummary createStudent(CreateStudentCommand command) {
        Account actor = requireActiveOwnerWithMfa(command.actorId());
        EmailAddress email = new EmailAddress(command.email());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            if (accountRepository.findByEmail(email).isPresent()) {
                throw new IdentityException(
                        ErrorCode.CONFLICT, "Já existe uma conta cadastrada com este e-mail.");
            }
            Account student =
                    Account.createPendingStudent(
                            UUID.randomUUID(), email, command.displayName(), now);
            Account saved = accountRepository.save(student);
            recordAudit(
                    actor.id(),
                    "STUDENT_CREATED",
                    "ACCOUNT",
                    saved.id().toString(),
                    AuditOutcome.SUCCESS,
                    "pending_activation",
                    command.traceId(),
                    now);
            return toStudentSummary(saved);
        });
    }

    @Override
    public InvitationIssuedResult issueInvitation(IssueInvitationCommand command) {
        Account actor = requireActiveOwnerWithMfa(command.actorId());
        Instant now = timeProvider.now();
        String rawToken = tokenCrypto.generateOpaqueToken();
        Instant expiresAt = now.plus(settings.invitationTtl());

        Account student =
                transactionPort.executeInTransaction(() -> {
                    Account target =
                            accountRepository
                                    .findById(command.studentId())
                                    .filter(account -> account.hasRole(Role.STUDENT))
                                    .orElseThrow(() ->
                                            new IdentityException(
                                                    ErrorCode.RESOURCE_NOT_FOUND,
                                                    "Aluno não encontrado."));
                    if (target.status() != AccountStatus.PENDING_ACTIVATION) {
                        throw new IdentityException(
                                ErrorCode.CONFLICT,
                                "Somente contas pendentes de ativação podem receber convite.");
                    }

                    invitationRepository.revokePendingByAccountId(target.id(), now);
                    Invitation invitation =
                            new Invitation(
                                    UUID.randomUUID(),
                                    target.id(),
                                    tokenCrypto.sha256Hex(rawToken),
                                    actor.id(),
                                    expiresAt,
                                    null,
                                    null,
                                    now);
                    invitationRepository.save(invitation);
                    recordAudit(
                            actor.id(),
                            "INVITATION_ISSUED",
                            "INVITATION",
                            invitation.id().toString(),
                            AuditOutcome.SUCCESS,
                            "account=" + target.id(),
                            command.traceId(),
                            now);
                    notificationPort.sendInvitation(
                            target.email(),
                            target.displayName(),
                            invitation.id(),
                            rawToken,
                            expiresAt);
                    return target;
                });

        Invitation stored =
                invitationRepository.findByTokenHash(tokenCrypto.sha256Hex(rawToken)).orElseThrow();
        return new InvitationIssuedResult(stored.id(), student.id(), expiresAt);
    }

    @Override
    public AdminAccountResult updateAccount(UpdateAccountCommand command) {
        Account actor = requireActiveOwnerWithMfa(command.actorId());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Account target =
                    accountRepository
                            .findById(command.targetAccountId())
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.RESOURCE_NOT_FOUND, "Conta não encontrada."));

            if (target.version() != command.expectedVersion()) {
                throw new IdentityException(
                        ErrorCode.STALE_VERSION,
                        "Versão desatualizada; recarregue a conta antes de atualizar.");
            }

            boolean wasActiveOwner = target.isActive() && target.isOwner();
            boolean willSuspend = command.status() == AccountStatus.SUSPENDED;
            boolean willRemoveOwnerRole =
                    command.roles() != null && !command.roles().contains(Role.OWNER);

            if (wasActiveOwner && (willSuspend || willRemoveOwnerRole)) {
                if (accountRepository.countActiveOwners() <= 1) {
                    recordAudit(
                            actor.id(),
                            "ACCOUNT_UPDATE_BLOCKED",
                            "ACCOUNT",
                            target.id().toString(),
                            AuditOutcome.DENIED,
                            "last_owner_protected",
                            command.traceId(),
                            now);
                    throw new IdentityException(
                            ErrorCode.LAST_OWNER_PROTECTED,
                            "Não é permitido suspender ou remover o último proprietário ativo.");
                }
            }

            if (command.roles() != null) {
                target.replaceRoles(command.roles(), now);
            }
            if (command.status() == AccountStatus.SUSPENDED) {
                target.suspend(now);
                sessionRepository.revokeAllByAccountId(target.id(), now, "ACCOUNT_SUSPENDED");
            } else if (command.status() == AccountStatus.ACTIVE) {
                target.reactivate(now);
            } else if (command.status() == AccountStatus.PENDING_ACTIVATION) {
                throw new IdentityException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Transição manual para PENDING_ACTIVATION não é permitida.");
            }

            Account saved =
                    accountRepository.saveCheckingVersion(target, command.expectedVersion());
            recordAudit(
                    actor.id(),
                    "ACCOUNT_UPDATED",
                    "ACCOUNT",
                    saved.id().toString(),
                    AuditOutcome.SUCCESS,
                    "status=" + saved.status(),
                    command.traceId(),
                    now);
            return new AdminAccountResult(
                    saved.id(),
                    saved.email().value(),
                    saved.displayName(),
                    saved.status(),
                    saved.roles(),
                    saved.version());
        });
    }

    @Override
    public CoachAssignmentResult assignCoach(AssignCoachCommand command) {
        Account actor = requireActiveOwnerWithMfa(command.actorId());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Account coach =
                    accountRepository
                            .findById(command.coachId())
                            .filter(account -> account.hasRole(Role.COACH) && account.isActive())
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.UNPROCESSABLE_ENTITY,
                                            "Treinador informado é inválido ou está inativo."));
            Account student =
                    accountRepository
                            .findById(command.studentId())
                            .filter(account -> account.hasRole(Role.STUDENT))
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.UNPROCESSABLE_ENTITY,
                                            "Aluno informado não encontrado."));

            if (coachAssignmentRepository
                    .findActiveByCoachAndStudent(coach.id(), student.id(), now)
                    .isPresent()) {
                throw new IdentityException(
                        ErrorCode.CONFLICT,
                        "Já existe vínculo ativo entre este treinador e aluno.");
            }

            Instant validFrom = command.validFrom() != null ? command.validFrom() : now;
            CoachAssignment assignment =
                    new CoachAssignment(
                            UUID.randomUUID(),
                            coach.id(),
                            student.id(),
                            validFrom,
                            command.validTo(),
                            null,
                            actor.id(),
                            now);
            CoachAssignment saved = coachAssignmentRepository.save(assignment);
            recordAudit(
                    actor.id(),
                    "COACH_ASSIGNED",
                    "COACH_ASSIGNMENT",
                    saved.id().toString(),
                    AuditOutcome.SUCCESS,
                    "coach=" + coach.id() + ",student=" + student.id(),
                    command.traceId(),
                    now);
            return new CoachAssignmentResult(
                    saved.id(),
                    saved.coachId(),
                    saved.studentId(),
                    saved.validFrom(),
                    saved.validTo(),
                    saved.revokedAt());
        });
    }

    @Override
    public void revokeCoachAssignment(UUID actorId, UUID assignmentId, String traceId) {
        Account actor = requireActiveOwnerWithMfa(actorId);
        Instant now = timeProvider.now();

        transactionPort.runInTransaction(() -> {
            CoachAssignment assignment =
                    coachAssignmentRepository
                            .findById(assignmentId)
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Vínculo não encontrado."));
            assignment.revoke(now);
            coachAssignmentRepository.save(assignment);
            recordAudit(
                    actor.id(),
                    "COACH_ASSIGNMENT_REVOKED",
                    "COACH_ASSIGNMENT",
                    assignment.id().toString(),
                    AuditOutcome.SUCCESS,
                    "revoked",
                    traceId,
                    now);
        });
    }

    private Account loadActiveActor(UUID actorId) {
        Account actor =
                accountRepository
                        .findById(actorId)
                        .orElseThrow(() ->
                                new IdentityException(
                                        ErrorCode.UNAUTHORIZED, "Conta não encontrada."));
        if (!actor.isActive()) {
            throw new IdentityException(ErrorCode.ACCOUNT_SUSPENDED, "Conta suspensa ou inativa.");
        }
        return actor;
    }

    private Account requireActiveOwnerWithMfa(UUID actorId) {
        Account actor = loadActiveActor(actorId);
        if (!actor.isOwner()) {
            throw new IdentityException(
                    ErrorCode.FORBIDDEN, "Operação restrita ao proprietário (OWNER).");
        }
        requireOwnerMfaActive(actor);
        return actor;
    }

    private void requireOwnerMfaActive(Account owner) {
        boolean hasActiveMfa =
                mfaRepository
                        .findFactorByAccountId(owner.id())
                        .map(MfaFactor::isActive)
                        .orElse(false);
        if (owner.mfaRequired() && !hasActiveMfa) {
            throw new IdentityException(
                    ErrorCode.MFA_REQUIRED,
                    "Ative e verifique o MFA antes de executar operações administrativas.");
        }
    }

    private static int normalizeLimit(int requestedLimit) {
        if (requestedLimit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(requestedLimit, MAX_LIMIT);
    }

    private static String encodeCursor(Account account) {
        String raw = account.createdAt().toEpochMilli() + ":" + account.id();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static CursorKey decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded =
                    new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = decoded.split(":", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor parts");
            }
            return new CursorKey(
                    Instant.ofEpochMilli(Long.parseLong(parts[0])), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException ex) {
            throw new IdentityException(
                    ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private static StudentSummary toStudentSummary(Account account) {
        return new StudentSummary(
                account.id(),
                account.email().value(),
                account.displayName(),
                account.status(),
                account.createdAt(),
                account.version());
    }

    private void recordAudit(
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            AuditOutcome outcome,
            String reason,
            String traceId,
            Instant now) {
        auditRepository.record(
                new IdentityAuditEntry(
                        UUID.randomUUID(),
                        actorId,
                        action,
                        targetType,
                        targetId,
                        outcome,
                        reason,
                        traceId,
                        now));
    }

    private record CursorKey(Instant createdAt, UUID id) {}
}
