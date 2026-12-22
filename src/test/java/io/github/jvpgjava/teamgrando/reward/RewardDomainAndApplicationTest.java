package io.github.jvpgjava.teamgrando.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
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
import io.github.jvpgjava.teamgrando.reward.application.usecase.RewardService;
import io.github.jvpgjava.teamgrando.reward.domain.exception.RewardException;
import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductKind;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardStockMovement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class RewardDomainAndApplicationTest {

    @Test
    void domainProductAndRedemptionInvariantsAndTransitions() {
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        UUID ownerId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        // Product validation errors
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                " ",
                                "T",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                5,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "INVALID CODE!",
                                "T",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                5,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "CODE-1",
                                " ",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                5,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "CODE-1",
                                "T",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                0,
                                5,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "CODE-1",
                                "T",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                -1,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "CODE-1",
                                "T",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                5,
                                0,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "CODE-1",
                                "T",
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                5,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                now.plusSeconds(60),
                                now,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        RewardProduct.create(
                                "CODE-1",
                                "x".repeat(161),
                                "D",
                                RewardProductKind.DIGITAL_BENEFIT,
                                10,
                                5,
                                1,
                                "v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                ownerId,
                                now))
                .isInstanceOf(RewardException.class);

        RewardProduct product =
                RewardProduct.create(
                        "ebook-hipertrofia",
                        "E-book Hipertrofia",
                        "Guia exclusivo Team Grando",
                        RewardProductKind.DIGITAL_BENEFIT,
                        25L,
                        2,
                        1,
                        "pol-2026-v1",
                        null,
                        now.minusSeconds(60),
                        now.plusSeconds(3600),
                        ownerId,
                        now);
        assertThat(product.code()).isEqualTo("EBOOK-HIPERTROFIA");
        assertThat(product.status()).isEqualTo(RewardProductStatus.DRAFT);
        assertThat(product.isRedeemableAt(now)).isFalse();

        // Update product & stock delta
        int delta =
                product.update(
                        "E-book Hipertrofia v2",
                        "Descrição atualizada",
                        30L,
                        5,
                        2,
                        false,
                        "pol-2026-v2",
                        RewardProductStatus.ACTIVE,
                        null,
                        null,
                        now);
        assertThat(delta).isEqualTo(3);
        assertThat(product.isRedeemableAt(now)).isTrue();
        assertThat(product.isRedeemableAt(now.minusSeconds(120))).isFalse();
        assertThat(product.isRedeemableAt(now.plusSeconds(7200))).isFalse();

        // Clear per-student limit + update error guards
        product.update(null, null, null, null, null, true, null, null, null, null, now);
        assertThat(product.perStudentLimit()).isNull();
        assertThatThrownBy(() ->
                        product.update(
                                null, null, 0L, null, null, false, null, null, null, null, now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        product.update(
                                null, null, null, -1, null, false, null, null, null, null, now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        product.update(
                                null, null, null, null, 0, false, null, null, null, null, now))
                .isInstanceOf(RewardException.class);

        // Stock transitions & guards
        assertThatThrownBy(() -> product.reserveStock(0, now)).isInstanceOf(RewardException.class);
        assertThatThrownBy(() -> product.reserveStock(6, now))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
        product.reserveStock(2, now);
        assertThat(product.stockAvailable()).isEqualTo(3);
        assertThat(product.stockReserved()).isEqualTo(2);
        product.releaseReservedStock(1, now);
        assertThat(product.stockAvailable()).isEqualTo(4);
        assertThat(product.stockReserved()).isEqualTo(1);
        product.consumeReservedStock(1, now);
        assertThat(product.stockReserved()).isZero();
        assertThatThrownBy(() -> product.releaseReservedStock(1, now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() -> product.consumeReservedStock(1, now))
                .isInstanceOf(RewardException.class);

        // Redemption creation & overflow guard
        assertThatThrownBy(() ->
                        RewardRedemption.createReserved(
                                studentId, product, 0, UUID.randomUUID(), now))
                .isInstanceOf(RewardException.class);
        RewardProduct expensive =
                RewardProduct.create(
                        "EXPENSIVE",
                        "Caro",
                        "Desc",
                        RewardProductKind.INTERNAL_PERK,
                        Long.MAX_VALUE / 2,
                        10,
                        null,
                        "v1",
                        RewardProductStatus.ACTIVE,
                        null,
                        null,
                        ownerId,
                        now);
        assertThatThrownBy(() ->
                        RewardRedemption.createReserved(
                                studentId, expensive, 3, UUID.randomUUID(), now))
                .isInstanceOf(RewardException.class);

        // Monotonic redemption state machine & idempotent replay
        RewardRedemption r1 =
                RewardRedemption.createReserved(studentId, product, 1, UUID.randomUUID(), now);
        UUID kApprove = UUID.randomUUID();
        assertThat(r1.transition(RedemptionStatus.APPROVED, "ok", null, ownerId, kApprove, now))
                .isEqualTo(RewardRedemption.TransitionOutcome.APPROVED_ONLY);
        assertThat(r1.transition(RedemptionStatus.APPROVED, "ok", null, ownerId, kApprove, now))
                .isEqualTo(RewardRedemption.TransitionOutcome.IDEMPOTENT_REPLAY);
        assertThatThrownBy(() ->
                        r1.transition(
                                RedemptionStatus.APPROVED,
                                "dup",
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(() ->
                        r1.transition(
                                RedemptionStatus.RESERVED,
                                "back",
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        r1.transition(
                                RedemptionStatus.REJECTED,
                                "  ",
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        r1.transition(
                                RedemptionStatus.REJECTED,
                                "r".repeat(501),
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(RewardException.class);
        assertThatThrownBy(() ->
                        r1.transition(
                                RedemptionStatus.FULFILLED,
                                "ok",
                                "f".repeat(121),
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(RewardException.class);

        UUID kFulfill = UUID.randomUUID();
        assertThat(
                        r1.transition(
                                RedemptionStatus.FULFILLED,
                                "entregue",
                                "VOUCHER-***99",
                                ownerId,
                                kFulfill,
                                now))
                .isEqualTo(RewardRedemption.TransitionOutcome.CONSUMED_FINAL);
        assertThat(
                        r1.transition(
                                RedemptionStatus.FULFILLED,
                                "entregue",
                                "VOUCHER-***99",
                                ownerId,
                                kFulfill,
                                now))
                .isEqualTo(RewardRedemption.TransitionOutcome.IDEMPOTENT_REPLAY);
        assertThatThrownBy(() ->
                        r1.transition(
                                RedemptionStatus.CANCELLED,
                                "late",
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Direct RESERVED -> FULFILLED and RESERVED -> FAILED
        RewardRedemption r2 =
                RewardRedemption.createReserved(studentId, product, 1, UUID.randomUUID(), now);
        assertThat(
                        r2.transition(
                                RedemptionStatus.FULFILLED,
                                null,
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isEqualTo(RewardRedemption.TransitionOutcome.CONSUMED_FINAL);
        assertThat(r2.decidedAt()).isNotNull();
        assertThat(r2.fulfilledAt()).isNotNull();

        RewardRedemption r3 =
                RewardRedemption.createReserved(studentId, product, 1, UUID.randomUUID(), now);
        assertThat(
                        r3.transition(
                                RedemptionStatus.FAILED,
                                "Falha de entrega",
                                null,
                                ownerId,
                                UUID.randomUUID(),
                                now))
                .isEqualTo(RewardRedemption.TransitionOutcome.RELEASED_RESERVATION);
    }

    @Test
    void serviceEnforcesAdr07GateIdempotencyLimitsBolaReconciliationAndAdminWorkflows() {
        AtomicReference<Instant> clockRef =
                new AtomicReference<>(Instant.parse("2026-12-21T14:00:00Z"));
        TimeProvider clock = clockRef::get;
        TransactionPort tx = Supplier::get;

        InMemoryProductRepo productRepo = new InMemoryProductRepo();
        InMemoryRedemptionRepo redemptionRepo = new InMemoryRedemptionRepo();
        InMemoryStockMovementRepo movementRepo = new InMemoryStockMovementRepo();
        FakeWalletPort walletPort = new FakeWalletPort();
        List<DomainEventEnvelope> events = new ArrayList<>();
        OutboxPublisherPort outbox = events::add;
        RecordAuditUseCase audit = cmd -> {};

        RewardService service =
                new RewardService(
                        productRepo,
                        redemptionRepo,
                        movementRepo,
                        walletPort,
                        outbox,
                        audit,
                        tx,
                        clock);

        UUID ownerId = UUID.randomUUID();
        UUID studentA = UUID.randomUUID();
        UUID studentB = UUID.randomUUID();
        RewardUseCase.Actor owner = new RewardUseCase.Actor(ownerId, Set.of("OWNER"), false);
        RewardUseCase.Actor ownerNoMfa = new RewardUseCase.Actor(ownerId, Set.of("OWNER"), true);
        RewardUseCase.Actor studentActor =
                new RewardUseCase.Actor(studentA, Set.of("STUDENT"), false);

        // ADR-07 OFF by default
        assertThat(service.listPublicRewards().rewardsEnabled()).isFalse();
        assertThat(service.listPublicRewards().cashPrizesEnabled()).isFalse();
        assertThat(service.listPublicRewards().items()).isEmpty();
        assertThatThrownBy(() ->
                        service.requestRedemption(
                                new RewardUseCase.RequestRedemptionCommand(
                                        studentA,
                                        UUID.randomUUID(),
                                        1,
                                        UUID.randomUUID(),
                                        "t-off")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);

        // Admin authorization checks
        assertThatThrownBy(() -> service.listAdminRewards(studentActor))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> service.listAdminRewards(ownerNoMfa))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        // Create & duplicate code check
        RewardProduct product =
                service.createProduct(
                        new RewardUseCase.CreateProductCommand(
                                owner,
                                "SHAKER-TG",
                                "Coqueteleira Team Grando",
                                "Coqueteleira oficial 700ml",
                                RewardProductKind.MERCH_PHYSICAL,
                                20L,
                                3,
                                2,
                                "pol-2026-v1",
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                "t-c1"));
        assertThat(service.listAdminRewards(owner)).hasSize(1);
        assertThat(service.reconcileProductStock(product.id()).balanced()).isTrue();

        assertThatThrownBy(() ->
                        service.createProduct(
                                new RewardUseCase.CreateProductCommand(
                                        owner,
                                        "shaker-tg",
                                        "Dup",
                                        "Dup",
                                        RewardProductKind.MERCH_PHYSICAL,
                                        20L,
                                        1,
                                        null,
                                        "v1",
                                        RewardProductStatus.DRAFT,
                                        null,
                                        null,
                                        "t-c2")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Update product: stale version, missing product, valid stock increase
        assertThatThrownBy(() ->
                        service.updateProduct(
                                new RewardUseCase.UpdateProductCommand(
                                        owner,
                                        product.id(),
                                        "Novo",
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        99L,
                                        "t-u-stale")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);
        assertThatThrownBy(() ->
                        service.updateProduct(
                                new RewardUseCase.UpdateProductCommand(
                                        owner,
                                        UUID.randomUUID(),
                                        "Novo",
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        0L,
                                        "t-u-404")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        RewardProduct updated =
                service.updateProduct(
                        new RewardUseCase.UpdateProductCommand(
                                owner,
                                product.id(),
                                "Coqueteleira Pro",
                                null,
                                25L,
                                4,
                                2,
                                false,
                                null,
                                RewardProductStatus.ACTIVE,
                                null,
                                null,
                                0L,
                                "t-u-ok"));
        assertThat(updated.version()).isEqualTo(1L);
        assertThat(service.reconcileProductStock(product.id()).balanced()).isTrue();

        // Turn ADR-07 ON
        walletPort.rewardsEnabled.set(true);
        walletPort.credit(studentA, 100L);
        assertThat(service.listPublicRewards().items()).hasSize(1);

        // Validation guards on requestRedemption
        assertThatThrownBy(() ->
                        service.requestRedemption(
                                new RewardUseCase.RequestRedemptionCommand(
                                        studentA, product.id(), 1, null, "t-null-idem")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() ->
                        service.requestRedemption(
                                new RewardUseCase.RequestRedemptionCommand(
                                        studentA,
                                        product.id(),
                                        0,
                                        UUID.randomUUID(),
                                        "t-zero-qty")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        service.requestRedemption(
                                new RewardUseCase.RequestRedemptionCommand(
                                        studentA,
                                        UUID.randomUUID(),
                                        1,
                                        UUID.randomUUID(),
                                        "t-404")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        // Reserve + idempotent replay
        UUID idem1 = UUID.randomUUID();
        RewardRedemption red1 =
                service.requestRedemption(
                        new RewardUseCase.RequestRedemptionCommand(
                                studentA, product.id(), 1, idem1, "t-r1"));
        RewardRedemption red1Replay =
                service.requestRedemption(
                        new RewardUseCase.RequestRedemptionCommand(
                                studentA, product.id(), 1, idem1, "t-r1-dup"));
        assertThat(red1Replay.id()).isEqualTo(red1.id());
        assertThat(walletPort.available(studentA)).isEqualTo(75L);
        assertThat(walletPort.reserved(studentA)).isEqualTo(25L);
        assertThat(service.reconcileProductStock(product.id()).balanced()).isTrue();

        // BOLA checks
        assertThat(service.getMyRedemption(studentA, red1.id()).id()).isEqualTo(red1.id());
        assertThatThrownBy(() -> service.getMyRedemption(studentB, red1.id()))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> service.getMyRedemption(studentA, UUID.randomUUID()))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        // Per-student limit (2) check: requesting qty=2 more exceeds limit 2
        assertThatThrownBy(() ->
                        service.requestRedemption(
                                new RewardUseCase.RequestRedemptionCommand(
                                        studentA, product.id(), 2, UUID.randomUUID(), "t-limit")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Cancel by another student blocked + null idem key blocked
        assertThatThrownBy(() ->
                        service.cancelMyRedemption(
                                new RewardUseCase.CancelRedemptionCommand(
                                        studentA, red1.id(), "nope", null, "t-c-null")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() ->
                        service.cancelMyRedemption(
                                new RewardUseCase.CancelRedemptionCommand(
                                        studentB,
                                        red1.id(),
                                        "bola",
                                        UUID.randomUUID(),
                                        "t-c-bola")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Cancel by student + idempotent replay
        UUID cancelIdem = UUID.randomUUID();
        RewardRedemption cancelled =
                service.cancelMyRedemption(
                        new RewardUseCase.CancelRedemptionCommand(
                                studentA, red1.id(), null, cancelIdem, "t-c-ok"));
        assertThat(cancelled.status()).isEqualTo(RedemptionStatus.CANCELLED);
        assertThat(walletPort.available(studentA)).isEqualTo(100L);
        assertThat(walletPort.reserved(studentA)).isZero();
        RewardRedemption cancelReplay =
                service.cancelMyRedemption(
                        new RewardUseCase.CancelRedemptionCommand(
                                studentA, red1.id(), null, cancelIdem, "t-c-dup"));
        assertThat(cancelReplay.status()).isEqualTo(RedemptionStatus.CANCELLED);
        assertThatThrownBy(() ->
                        service.cancelMyRedemption(
                                new RewardUseCase.CancelRedemptionCommand(
                                        studentA,
                                        red1.id(),
                                        "again",
                                        UUID.randomUUID(),
                                        "t-c-again")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Second redemption -> APPROVED -> FULFILLED
        clockRef.set(clockRef.get().plusSeconds(10));
        RewardRedemption red2 =
                service.requestRedemption(
                        new RewardUseCase.RequestRedemptionCommand(
                                studentA, product.id(), 1, UUID.randomUUID(), "t-r2"));
        assertThatThrownBy(() ->
                        service.transitionRedemption(
                                new RewardUseCase.TransitionRedemptionCommand(
                                        owner,
                                        red2.id(),
                                        RedemptionStatus.APPROVED,
                                        "ok",
                                        null,
                                        null,
                                        "t-tr-null")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        RewardRedemption approved =
                service.transitionRedemption(
                        new RewardUseCase.TransitionRedemptionCommand(
                                owner,
                                red2.id(),
                                RedemptionStatus.APPROVED,
                                "Verificado",
                                null,
                                UUID.randomUUID(),
                                "t-tr-app"));
        assertThat(approved.status()).isEqualTo(RedemptionStatus.APPROVED);
        // Student cannot cancel after APPROVED
        assertThatThrownBy(() ->
                        service.cancelMyRedemption(
                                new RewardUseCase.CancelRedemptionCommand(
                                        studentA,
                                        red2.id(),
                                        "late",
                                        UUID.randomUUID(),
                                        "t-c-late")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        RewardRedemption fulfilled =
                service.transitionRedemption(
                        new RewardUseCase.TransitionRedemptionCommand(
                                owner,
                                red2.id(),
                                RedemptionStatus.FULFILLED,
                                "Enviado",
                                "TRACK-***12",
                                UUID.randomUUID(),
                                "t-tr-ful"));
        assertThat(fulfilled.status()).isEqualTo(RedemptionStatus.FULFILLED);
        assertThat(walletPort.available(studentA)).isEqualTo(75L);
        assertThat(walletPort.reserved(studentA)).isZero();
        assertThat(service.reconcileProductStock(product.id()).balanced()).isTrue();

        // Pagination + invalid cursor
        RewardUseCase.RedemptionPageResult myPage1 =
                service.listMyRedemptions(
                        new RewardUseCase.ListMyRedemptionsQuery(studentA, null, 1));
        assertThat(myPage1.hasMore()).isTrue();
        RewardUseCase.RedemptionPageResult myPage2 =
                service.listMyRedemptions(
                        new RewardUseCase.ListMyRedemptionsQuery(
                                studentA, myPage1.nextCursor(), 0));
        assertThat(myPage2.items()).hasSize(1);
        assertThat(
                        service.listAdminRedemptions(
                                        new RewardUseCase.ListAdminRedemptionsQuery(
                                                owner, RedemptionStatus.FULFILLED, null, 10))
                                .items())
                .hasSize(1);
        assertThatThrownBy(() ->
                        service.listMyRedemptions(
                                new RewardUseCase.ListMyRedemptionsQuery(
                                        studentA, "bad-cursor", 10)))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() -> service.reconcileProductStock(UUID.randomUUID()))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        // Paused product cannot be redeemed
        service.updateProduct(
                new RewardUseCase.UpdateProductCommand(
                        owner,
                        product.id(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        false,
                        null,
                        RewardProductStatus.PAUSED,
                        null,
                        null,
                        updated.version(),
                        "t-pause"));
        assertThatThrownBy(() ->
                        service.requestRedemption(
                                new RewardUseCase.RequestRedemptionCommand(
                                        studentA, product.id(), 1, UUID.randomUUID(), "t-paused")))
                .isInstanceOf(RewardException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
    }

    private static final class FakeWalletPort implements RewardWalletPort {
        final AtomicBoolean rewardsEnabled = new AtomicBoolean(false);
        final Map<UUID, Long> avail = new HashMap<>();
        final Map<UUID, Long> res = new HashMap<>();

        void credit(UUID studentId, long amount) {
            avail.merge(studentId, amount, Long::sum);
        }

        long available(UUID studentId) {
            return avail.getOrDefault(studentId, 0L);
        }

        long reserved(UUID studentId) {
            return res.getOrDefault(studentId, 0L);
        }

        @Override
        public boolean rewardsEnabled() {
            return rewardsEnabled.get();
        }

        @Override
        public boolean cashPrizesEnabled() {
            return false;
        }

        @Override
        public void lockWallet(UUID studentId) {}

        @Override
        public void reserveGc(UUID studentId, long amount) {
            long cur = available(studentId);
            if (cur < amount) {
                throw new RewardException(ErrorCode.UNPROCESSABLE_ENTITY, "Saldo insuficiente");
            }
            avail.put(studentId, cur - amount);
            res.merge(studentId, amount, Long::sum);
        }

        @Override
        public void releaseReservedGc(UUID studentId, long amount) {
            res.put(studentId, reserved(studentId) - amount);
            avail.merge(studentId, amount, Long::sum);
        }

        @Override
        public void consumeReservedGc(
                UUID studentId, long amount, UUID redemptionId, String reason, String traceId) {
            res.put(studentId, reserved(studentId) - amount);
        }
    }

    private static final class InMemoryProductRepo implements RewardProductRepository {
        private final Map<UUID, RewardProduct> store = new HashMap<>();

        @Override
        public List<RewardProduct> findAll() {
            return List.copyOf(store.values());
        }

        @Override
        public List<RewardProduct> findActiveAt(Instant now) {
            return store.values().stream().filter(p -> p.isRedeemableAt(now)).toList();
        }

        @Override
        public Optional<RewardProduct> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<RewardProduct> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public boolean existsByCode(String code) {
            return store.values().stream().anyMatch(p -> p.code().equals(code));
        }

        @Override
        public RewardProduct insert(RewardProduct product) {
            store.put(product.id(), product);
            return product;
        }

        @Override
        public RewardProduct updateCheckingVersion(RewardProduct product, long expectedVersion) {
            product.setVersion(expectedVersion + 1);
            store.put(product.id(), product);
            return product;
        }

        @Override
        public RewardProduct updateLocked(RewardProduct product) {
            product.setVersion(product.version() + 1);
            store.put(product.id(), product);
            return product;
        }
    }

    private static final class InMemoryRedemptionRepo implements RewardRedemptionRepository {
        private final Map<UUID, RewardRedemption> store = new HashMap<>();

        @Override
        public Optional<RewardRedemption> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<RewardRedemption> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public Optional<RewardRedemption> findByStudentAndIdempotencyKey(
                UUID studentId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(r ->
                            r.studentId().equals(studentId)
                                    && r.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public long countActiveOrFulfilledQuantityForStudentProduct(
                UUID studentId, UUID productId) {
            return store.values().stream()
                    .filter(r ->
                            r.studentId().equals(studentId)
                                    && r.productId().equals(productId)
                                    && (r.status() == RedemptionStatus.RESERVED
                                            || r.status() == RedemptionStatus.APPROVED
                                            || r.status() == RedemptionStatus.FULFILLED))
                    .mapToLong(RewardRedemption::quantity)
                    .sum();
        }

        @Override
        public List<RewardRedemption> findByStudentPage(
                UUID studentId, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
            return store.values().stream()
                    .filter(r -> r.studentId().equals(studentId))
                    .filter(r -> beforeCursor(r, cursorCreatedAt, cursorId))
                    .sorted(
                            Comparator.comparing(RewardRedemption::createdAt)
                                    .reversed()
                                    .thenComparing(
                                            Comparator.comparing(RewardRedemption::id).reversed()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public List<RewardRedemption> findAdminPage(
                RedemptionStatus status, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
            return store.values().stream()
                    .filter(r -> status == null || r.status() == status)
                    .filter(r -> beforeCursor(r, cursorCreatedAt, cursorId))
                    .sorted(
                            Comparator.comparing(RewardRedemption::createdAt)
                                    .reversed()
                                    .thenComparing(
                                            Comparator.comparing(RewardRedemption::id).reversed()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public RewardRedemption insert(RewardRedemption redemption) {
            store.put(redemption.id(), redemption);
            return redemption;
        }

        @Override
        public RewardRedemption update(RewardRedemption redemption) {
            redemption.setVersion(redemption.version() + 1);
            store.put(redemption.id(), redemption);
            return redemption;
        }

        private static boolean beforeCursor(
                RewardRedemption r, Instant cursorCreatedAt, UUID cursorId) {
            if (cursorCreatedAt == null || cursorId == null) {
                return true;
            }
            int cmp = r.createdAt().compareTo(cursorCreatedAt);
            return cmp < 0 || (cmp == 0 && r.id().compareTo(cursorId) < 0);
        }
    }

    private static final class InMemoryStockMovementRepo implements RewardStockMovementRepository {
        private final List<RewardStockMovement> movements = new ArrayList<>();

        @Override
        public RewardStockMovement insert(RewardStockMovement movement) {
            movements.add(movement);
            return movement;
        }

        @Override
        public StockMovementTotals sumMovementsByProduct(UUID productId) {
            int avail =
                    movements.stream()
                            .filter(m -> m.productId().equals(productId))
                            .mapToInt(RewardStockMovement::deltaAvailable)
                            .sum();
            int res =
                    movements.stream()
                            .filter(m -> m.productId().equals(productId))
                            .mapToInt(RewardStockMovement::deltaReserved)
                            .sum();
            return new StockMovementTotals(avail, res);
        }
    }
}
