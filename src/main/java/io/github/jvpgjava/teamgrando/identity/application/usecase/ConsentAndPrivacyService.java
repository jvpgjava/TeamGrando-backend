package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ConsentAndPrivacyUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PrivacyRequestRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequest;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class ConsentAndPrivacyService implements ConsentAndPrivacyUseCase {

    private final AccountRepository accountRepository;
    private final ConsentRepository consentRepository;
    private final PrivacyRequestRepository privacyRequestRepository;
    private final IdentityAuditRepository auditRepository;
    private final TokenCryptoPort tokenCrypto;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final IdentityPolicySettings settings;

    public ConsentAndPrivacyService(
            AccountRepository accountRepository,
            ConsentRepository consentRepository,
            PrivacyRequestRepository privacyRequestRepository,
            IdentityAuditRepository auditRepository,
            TokenCryptoPort tokenCrypto,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        this.accountRepository = accountRepository;
        this.consentRepository = consentRepository;
        this.privacyRequestRepository = privacyRequestRepository;
        this.auditRepository = auditRepository;
        this.tokenCrypto = tokenCrypto;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
    }

    @Override
    public List<ConsentRecord> listMyConsents(UUID actorId) {
        loadActiveAccount(actorId);
        return consentRepository.findByAccountId(actorId);
    }

    @Override
    public ConsentRecord recordConsent(RecordConsentCommand command) {
        if (command.policyVersion() == null || command.policyVersion().isBlank()) {
            throw new IdentityException(
                    ErrorCode.VALIDATION_ERROR, "Versão da política é obrigatória.");
        }
        if (command.purpose() == ConsentPurpose.HEALTH_DATA_SHARING
                && command.choice() == ConsentChoice.GRANTED
                && !settings.healthDataEnabled()) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Compartilhamento de dados de saúde está desativado aguardando aprovação do"
                            + " gate regulatório.");
        }
        if (command.purpose() == ConsentPurpose.AGE_18_CONFIRMATION
                && command.choice() == ConsentChoice.REVOKED
                && settings.pilotAdultOnly()) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Política piloto exige 18+; utilize o pedido de exclusão de privacidade para"
                            + " encerrar a conta.");
        }

        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            Account account = loadActiveAccount(command.actorId());
            ConsentRecord record =
                    new ConsentRecord(
                            UUID.randomUUID(),
                            account.id(),
                            command.policyVersion().trim(),
                            command.purpose(),
                            command.choice(),
                            now);
            ConsentRecord saved = consentRepository.save(record);
            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            account.id(),
                            "CONSENT_RECORDED",
                            "CONSENT",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.purpose() + ":" + saved.choice(),
                            command.traceId(),
                            now));
            return saved;
        });
    }

    @Override
    public PrivacyRequestResult submitPrivacyRequest(SubmitPrivacyRequestCommand command) {
        if (command.idempotencyKey() == null) {
            throw new IdentityException(
                    ErrorCode.VALIDATION_ERROR, "Cabeçalho Idempotency-Key (UUID) é obrigatório.");
        }
        String normalizedReason = command.reason() == null ? "" : command.reason().trim();
        String requestHash =
                tokenCrypto.sha256Hex(command.requestType().name() + "|" + normalizedReason);
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Account account = loadActiveAccount(command.actorId());
            Optional<PrivacyRequest> existing =
                    privacyRequestRepository.findByAccountIdAndIdempotencyKey(
                            account.id(), command.idempotencyKey());
            if (existing.isPresent()) {
                PrivacyRequest found = existing.get();
                if (!found.requestHash().equals(requestHash)) {
                    throw new IdentityException(
                            ErrorCode.IDEMPOTENCY_CONFLICT,
                            "Idempotency-Key já utilizada com conteúdo diferente.");
                }
                return toResult(found, true);
            }

            PrivacyRequest created =
                    new PrivacyRequest(
                            UUID.randomUUID(),
                            account.id(),
                            command.requestType(),
                            PrivacyRequestStatus.REQUESTED,
                            normalizedReason.isEmpty() ? null : normalizedReason,
                            command.idempotencyKey(),
                            requestHash,
                            now,
                            now);
            PrivacyRequest saved = privacyRequestRepository.save(created);
            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            account.id(),
                            "PRIVACY_REQUEST_SUBMITTED",
                            "PRIVACY_REQUEST",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.requestType().name(),
                            command.traceId(),
                            now));
            return toResult(saved, false);
        });
    }

    @Override
    public PrivacyRequestResult getMyPrivacyRequest(UUID actorId, UUID requestId) {
        loadActiveAccount(actorId);
        PrivacyRequest found =
                privacyRequestRepository
                        .findById(requestId)
                        .filter(request -> request.accountId().equals(actorId))
                        .orElseThrow(() ->
                                new IdentityException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Pedido de privacidade não encontrado."));
        return toResult(found, false);
    }

    private Account loadActiveAccount(UUID actorId) {
        Account account =
                accountRepository
                        .findById(actorId)
                        .orElseThrow(() ->
                                new IdentityException(
                                        ErrorCode.UNAUTHORIZED, "Conta não encontrada."));
        if (!account.isActive()) {
            throw new IdentityException(ErrorCode.ACCOUNT_SUSPENDED, "Conta suspensa ou inativa.");
        }
        return account;
    }

    private static PrivacyRequestResult toResult(PrivacyRequest request, boolean replayed) {
        return new PrivacyRequestResult(
                request.id(),
                request.requestType(),
                request.status(),
                request.reason(),
                request.requestedAt(),
                request.updatedAt(),
                replayed);
    }
}
