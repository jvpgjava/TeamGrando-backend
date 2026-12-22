package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.game.application.GameFeatureSettings;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.game.application.port.out.GameAccountRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.in.RewardUseCase;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardProductRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardRedemptionRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardStockMovementRepository;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardWalletPort;
import io.github.jvpgjava.teamgrando.reward.application.usecase.RewardService;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RewardWiringConfig {

    @Bean
    public RewardWalletPort rewardWalletPort(
            GameFeatureSettings featureSettings,
            GameAccountRepository gameAccountRepository,
            GameEconomyUseCase gameEconomyUseCase,
            TimeProvider timeProvider) {
        return new RewardWalletPort() {
            @Override
            public boolean rewardsEnabled() {
                return featureSettings.rewardsEnabled();
            }

            @Override
            public boolean cashPrizesEnabled() {
                return featureSettings.cashPrizesEnabled();
            }

            @Override
            public void lockWallet(UUID studentId) {
                gameAccountRepository.ensureAndLock(studentId, timeProvider.now());
            }

            @Override
            public void reserveGc(UUID studentId, long amount) {
                gameEconomyUseCase.reserveGc(studentId, amount);
            }

            @Override
            public void releaseReservedGc(UUID studentId, long amount) {
                gameEconomyUseCase.releaseReservedGc(studentId, amount);
            }

            @Override
            public void consumeReservedGc(
                    UUID studentId, long amount, UUID redemptionId, String reason, String traceId) {
                gameEconomyUseCase.consumeReservedGc(
                        studentId, amount, redemptionId, reason, traceId);
            }
        };
    }

    @Bean
    public RewardUseCase rewardUseCase(
            RewardProductRepository productRepository,
            RewardRedemptionRepository redemptionRepository,
            RewardStockMovementRepository stockMovementRepository,
            RewardWalletPort walletPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new RewardService(
                productRepository,
                redemptionRepository,
                stockMovementRepository,
                walletPort,
                outboxPublisher,
                auditUseCase,
                transactionPort,
                timeProvider);
    }
}
