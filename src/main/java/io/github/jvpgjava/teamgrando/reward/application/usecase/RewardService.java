package io.github.jvpgjava.teamgrando.reward.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.reward.application.port.in.RewardUseCase;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardProductRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardRedemptionRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardStockMovementRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardWalletPort;
import io.github.jvpgjava.teamgrando.reward.domain.exception.RewardException;
import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardStockMovement;
import io.github.jvpgjava.teamgrando.reward.domain.model.StockMovementType;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class RewardService implements RewardUseCase {

    private final RewardProductRepository productRepository;
    private final RewardRedemptionRepository redemptionRepository;
    private final RewardStockMovementRepository stockMovementRepository;
    private final RewardWalletPort walletPort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public RewardService(
            RewardProductRepository productRepository,
            RewardRedemptionRepository redemptionRepository,
            RewardStockMovementRepository stockMovementRepository,
            RewardWalletPort walletPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.productRepository = productRepository;
        this.redemptionRepository = redemptionRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.walletPort = walletPort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public CatalogView listPublicRewards() {
        if (!walletPort.rewardsEnabled()) {
            return new CatalogView(false, false, List.of());
        }
        return new CatalogView(true, false, productRepository.findActiveAt(timeProvider.now()));
    }

    @Override
    public List<RewardProduct> listAdminRewards(Actor actor) {
        requireOwnerWithMfa(actor);
        return productRepository.findAll();
    }

    @Override
    public RewardProduct createProduct(CreateProductCommand command) {
        requireOwnerWithMfa(command.actor());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            RewardProduct product =
                    RewardProduct.create(
                            command.code(),
                            command.title(),
                            command.description(),
                            command.kind(),
                            command.priceGc(),
                            command.stockAvailable(),
                            command.perStudentLimit(),
                            command.policyVersion(),
                            command.status(),
                            command.validFrom(),
                            command.validTo(),
                            command.actor().actorId(),
                            now);
            if (productRepository.existsByCode(product.code())) {
                throw new RewardException(
                        ErrorCode.CONFLICT, "Já existe um produto de recompensa com este código.");
            }
            RewardProduct saved = productRepository.insert(product);
            if (saved.stockAvailable() > 0) {
                stockMovementRepository.insert(
                        new RewardStockMovement(
                                UUID.randomUUID(),
                                saved.id(),
                                null,
                                StockMovementType.INITIAL_STOCK,
                                saved.stockAvailable(),
                                0,
                                command.actor().actorId(),
                                "Estoque inicial do produto " + saved.code(),
                                now));
            }
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "REWARD_PRODUCT_CREATED",
                            "REWARD_PRODUCT",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.code(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public RewardProduct updateProduct(UpdateProductCommand command) {
        requireOwnerWithMfa(command.actor());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            RewardProduct product =
                    productRepository
                            .findByIdForUpdate(command.productId())
                            .orElseThrow(() ->
                                    new RewardException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Produto de recompensa não encontrado."));
            if (product.version() != command.expectedVersion()) {
                throw new RewardException(
                        ErrorCode.STALE_VERSION,
                        "Versão do produto desatualizada. Recarregue antes de salvar.");
            }
            int stockDelta =
                    product.update(
                            command.title(),
                            command.description(),
                            command.priceGc(),
                            command.stockAvailable(),
                            command.perStudentLimit(),
                            command.clearPerStudentLimit(),
                            command.policyVersion(),
                            command.status(),
                            command.validFrom(),
                            command.validTo(),
                            now);
            RewardProduct updated =
                    productRepository.updateCheckingVersion(product, command.expectedVersion());
            if (stockDelta != 0) {
                stockMovementRepository.insert(
                        new RewardStockMovement(
                                UUID.randomUUID(),
                                updated.id(),
                                null,
                                StockMovementType.ADJUSTMENT,
                                stockDelta,
                                0,
                                command.actor().actorId(),
                                "Ajuste administrativo de estoque",
                                now));
            }
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "REWARD_PRODUCT_UPDATED",
                            "REWARD_PRODUCT",
                            updated.id().toString(),
                            AuditOutcome.SUCCESS,
                            "status=" + updated.status() + ",stockDelta=" + stockDelta,
                            command.traceId()));
            return updated;
        });
    }

    @Override
    public RewardRedemption requestRedemption(RequestRedemptionCommand command) {
        if (!walletPort.rewardsEnabled()) {
            throw new RewardException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "Resgate de recompensas está desativado aguardando aprovação do gate ADR-07.");
        }
        if (command.idempotencyKey() == null) {
            throw new RewardException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para solicitar resgate.");
        }
        if (command.quantity() < 1) {
            throw new RewardException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Quantidade de resgate deve ser >= 1.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            // Canonical lock order: wallet FIRST, then product (prevents deadlocks under races)
            walletPort.lockWallet(command.studentId());

            Optional<RewardRedemption> existing =
                    redemptionRepository.findByStudentAndIdempotencyKey(
                            command.studentId(), command.idempotencyKey());
            if (existing.isPresent()) {
                return existing.get();
            }

            RewardProduct product =
                    productRepository
                            .findByIdForUpdate(command.productId())
                            .orElseThrow(() ->
                                    new RewardException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Produto de recompensa não encontrado."));
            if (!product.isRedeemableAt(now)) {
                throw new RewardException(
                        ErrorCode.CONFLICT,
                        "Este produto de recompensa não está disponível para resgate no momento.");
            }
            if (product.perStudentLimit() != null) {
                long alreadyUsed =
                        redemptionRepository.countActiveOrFulfilledQuantityForStudentProduct(
                                command.studentId(), product.id());
                if (alreadyUsed + command.quantity() > product.perStudentLimit()) {
                    throw new RewardException(
                            ErrorCode.CONFLICT,
                            "Limite máximo por aluno atingido para esta recompensa.");
                }
            }

            RewardRedemption redemption =
                    RewardRedemption.createReserved(
                            command.studentId(),
                            product,
                            command.quantity(),
                            command.idempotencyKey(),
                            now);

            // Reserve GC & stock atomically inside the same transaction
            walletPort.reserveGc(command.studentId(), redemption.totalCostGcSnapshot());
            product.reserveStock(command.quantity(), now);
            productRepository.updateLocked(product);

            RewardRedemption saved = redemptionRepository.insert(redemption);
            stockMovementRepository.insert(
                    new RewardStockMovement(
                            UUID.randomUUID(),
                            product.id(),
                            saved.id(),
                            StockMovementType.RESERVE,
                            -command.quantity(),
                            command.quantity(),
                            command.studentId(),
                            "Reserva de estoque para resgate",
                            now));

            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "RedemptionReserved.v1",
                            1,
                            saved.id(),
                            now,
                            command.traceId() != null ? command.traceId() : "reward-reserve",
                            Map.of(
                                    "redemptionId", saved.id().toString(),
                                    "studentId", saved.studentId().toString(),
                                    "productId", saved.productId().toString(),
                                    "status", saved.status().name())));

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "REWARD_REDEMPTION_RESERVED",
                            "REWARD_REDEMPTION",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "product=" + saved.productCodeSnapshot() + ",qty=" + saved.quantity(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public RedemptionPageResult listMyRedemptions(ListMyRedemptionsQuery query) {
        int limit = normalizeLimit(query.limit());
        DecodedCursor cursor = decodeCursor(query.cursor());
        List<RewardRedemption> fetched =
                redemptionRepository.findByStudentPage(
                        query.studentId(),
                        cursor != null ? cursor.ts() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        return toPageResult(fetched, limit);
    }

    @Override
    public RewardRedemption getMyRedemption(UUID studentId, UUID redemptionId) {
        RewardRedemption redemption =
                redemptionRepository
                        .findById(redemptionId)
                        .orElseThrow(() ->
                                new RewardException(
                                        ErrorCode.RESOURCE_NOT_FOUND, "Resgate não encontrado."));
        if (!redemption.studentId().equals(studentId)) {
            throw new RewardException(
                    ErrorCode.FORBIDDEN, "Você não possui permissão para visualizar este resgate.");
        }
        return redemption;
    }

    @Override
    public RewardRedemption cancelMyRedemption(CancelRedemptionCommand command) {
        if (command.idempotencyKey() == null) {
            throw new RewardException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para cancelar resgate.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            RewardRedemption probe =
                    redemptionRepository
                            .findById(command.redemptionId())
                            .orElseThrow(() ->
                                    new RewardException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Resgate não encontrado."));
            if (!probe.studentId().equals(command.studentId())) {
                throw new RewardException(
                        ErrorCode.FORBIDDEN,
                        "Somente o titular do resgate pode cancelar este pedido.");
            }
            if (probe.status() != RedemptionStatus.RESERVED
                    && !(probe.status() == RedemptionStatus.CANCELLED
                            && command.idempotencyKey().equals(probe.lastTransitionIdemKey()))) {
                throw new RewardException(
                        ErrorCode.CONFLICT,
                        "Somente resgates ainda em estado RESERVED podem ser cancelados pelo"
                                + " aluno.");
            }
            return executeTransitionLocked(
                    probe.studentId(),
                    probe.productId(),
                    probe.id(),
                    RedemptionStatus.CANCELLED,
                    command.reason() != null ? command.reason() : "Cancelado pelo aluno",
                    null,
                    command.studentId(),
                    command.idempotencyKey(),
                    command.traceId(),
                    now);
        });
    }

    @Override
    public RedemptionPageResult listAdminRedemptions(ListAdminRedemptionsQuery query) {
        requireOwnerWithMfa(query.actor());
        int limit = normalizeLimit(query.limit());
        DecodedCursor cursor = decodeCursor(query.cursor());
        List<RewardRedemption> fetched =
                redemptionRepository.findAdminPage(
                        query.status(),
                        cursor != null ? cursor.ts() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        return toPageResult(fetched, limit);
    }

    @Override
    public RewardRedemption transitionRedemption(TransitionRedemptionCommand command) {
        requireOwnerWithMfa(command.actor());
        if (command.idempotencyKey() == null) {
            throw new RewardException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para transição de resgate.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            RewardRedemption probe =
                    redemptionRepository
                            .findById(command.redemptionId())
                            .orElseThrow(() ->
                                    new RewardException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Resgate não encontrado."));
            return executeTransitionLocked(
                    probe.studentId(),
                    probe.productId(),
                    probe.id(),
                    command.targetStatus(),
                    command.reason(),
                    command.fulfillmentRef(),
                    command.actor().actorId(),
                    command.idempotencyKey(),
                    command.traceId(),
                    now);
        });
    }

    @Override
    public StockReconciliationReport reconcileProductStock(UUID productId) {
        RewardProduct product =
                productRepository
                        .findById(productId)
                        .orElseThrow(() ->
                                new RewardException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Produto de recompensa não encontrado."));
        RewardStockMovementRepository.StockMovementTotals totals =
                stockMovementRepository.sumMovementsByProduct(productId);
        boolean balanced =
                product.stockAvailable() == totals.sumDeltaAvailable()
                        && product.stockReserved() == totals.sumDeltaReserved();
        return new StockReconciliationReport(
                productId,
                balanced,
                product.stockAvailable(),
                totals.sumDeltaAvailable(),
                product.stockReserved(),
                totals.sumDeltaReserved());
    }

    private RewardRedemption executeTransitionLocked(
            UUID studentId,
            UUID productId,
            UUID redemptionId,
            RedemptionStatus targetStatus,
            String reason,
            String fulfillmentRef,
            UUID actorId,
            UUID idempotencyKey,
            String traceId,
            Instant now) {
        // Canonical lock order: wallet -> product -> redemption
        walletPort.lockWallet(studentId);
        RewardProduct product =
                productRepository
                        .findByIdForUpdate(productId)
                        .orElseThrow(() ->
                                new RewardException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Produto de recompensa não encontrado."));
        RewardRedemption redemption =
                redemptionRepository
                        .findByIdForUpdate(redemptionId)
                        .orElseThrow(() ->
                                new RewardException(
                                        ErrorCode.RESOURCE_NOT_FOUND, "Resgate não encontrado."));

        RewardRedemption.TransitionOutcome outcome =
                redemption.transition(
                        targetStatus, reason, fulfillmentRef, actorId, idempotencyKey, now);
        if (outcome == RewardRedemption.TransitionOutcome.IDEMPOTENT_REPLAY) {
            return redemption;
        }

        if (outcome == RewardRedemption.TransitionOutcome.CONSUMED_FINAL) {
            walletPort.consumeReservedGc(
                    studentId,
                    redemption.totalCostGcSnapshot(),
                    redemption.id(),
                    "Resgate concluído: " + redemption.productCodeSnapshot(),
                    traceId);
            product.consumeReservedStock(redemption.quantity(), now);
            productRepository.updateLocked(product);
            stockMovementRepository.insert(
                    new RewardStockMovement(
                            UUID.randomUUID(),
                            product.id(),
                            redemption.id(),
                            StockMovementType.FULFILL_CONSUME,
                            0,
                            -redemption.quantity(),
                            actorId,
                            "Baixa definitiva de estoque no fulfillment",
                            now));
            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "RedemptionFulfilled.v1",
                            1,
                            redemption.id(),
                            now,
                            traceId != null ? traceId : "reward-fulfill",
                            Map.of(
                                    "redemptionId", redemption.id().toString(),
                                    "studentId", studentId.toString(),
                                    "status", redemption.status().name())));
        } else if (outcome == RewardRedemption.TransitionOutcome.RELEASED_RESERVATION) {
            walletPort.releaseReservedGc(studentId, redemption.totalCostGcSnapshot());
            product.releaseReservedStock(redemption.quantity(), now);
            productRepository.updateLocked(product);
            stockMovementRepository.insert(
                    new RewardStockMovement(
                            UUID.randomUUID(),
                            product.id(),
                            redemption.id(),
                            StockMovementType.RELEASE,
                            redemption.quantity(),
                            -redemption.quantity(),
                            actorId,
                            "Liberação de estoque por " + redemption.status().name(),
                            now));
            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "RedemptionCancelled.v1",
                            1,
                            redemption.id(),
                            now,
                            traceId != null ? traceId : "reward-release",
                            Map.of(
                                    "redemptionId", redemption.id().toString(),
                                    "studentId", studentId.toString(),
                                    "status", redemption.status().name())));
        }

        RewardRedemption updated = redemptionRepository.update(redemption);
        auditUseCase.record(
                new RecordAuditUseCase.RecordAuditCommand(
                        actorId,
                        "REWARD_REDEMPTION_" + updated.status().name(),
                        "REWARD_REDEMPTION",
                        updated.id().toString(),
                        AuditOutcome.SUCCESS,
                        "qty=" + updated.quantity() + ",costGc=" + updated.totalCostGcSnapshot(),
                        traceId));
        return updated;
    }

    private static void requireOwnerWithMfa(Actor actor) {
        if (actor == null || actor.roles() == null || !actor.roles().contains("OWNER")) {
            throw new RewardException(
                    ErrorCode.FORBIDDEN,
                    "Gestão administrativa de recompensas restrita a OWNER autorizado.");
        }
        if (actor.mfaEnrollmentRequired()) {
            throw new RewardException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para esta operação.");
        }
    }

    private static int normalizeLimit(int requested) {
        if (requested < 1) {
            return 20;
        }
        return Math.min(requested, 100);
    }

    private static RedemptionPageResult toPageResult(List<RewardRedemption> fetched, int limit) {
        boolean hasMore = fetched.size() > limit;
        List<RewardRedemption> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore ? encodeCursor(page.getLast().createdAt(), page.getLast().id()) : null;
        return new RedemptionPageResult(List.copyOf(page), nextCursor, hasMore);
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
            throw new RewardException(ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record DecodedCursor(Instant ts, UUID id) {}
}
