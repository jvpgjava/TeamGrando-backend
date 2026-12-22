package io.github.jvpgjava.teamgrando.reward.application.port.out;

import java.util.UUID;

public interface RewardWalletPort {

    boolean rewardsEnabled();

    boolean cashPrizesEnabled();

    void lockWallet(UUID studentId);

    void reserveGc(UUID studentId, long amount);

    void releaseReservedGc(UUID studentId, long amount);

    void consumeReservedGc(
            UUID studentId, long amount, UUID redemptionId, String reason, String traceId);
}
