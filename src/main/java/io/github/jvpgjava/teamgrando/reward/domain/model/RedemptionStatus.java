package io.github.jvpgjava.teamgrando.reward.domain.model;

public enum RedemptionStatus {
    RESERVED,
    APPROVED,
    FULFILLED,
    REJECTED,
    CANCELLED,
    FAILED;

    public boolean isTerminal() {
        return this == FULFILLED || this == REJECTED || this == CANCELLED || this == FAILED;
    }
}
