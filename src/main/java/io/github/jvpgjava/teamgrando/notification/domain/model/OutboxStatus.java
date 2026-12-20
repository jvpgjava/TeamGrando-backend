package io.github.jvpgjava.teamgrando.notification.domain.model;

public enum OutboxStatus {
    PENDING,
    PROCESSING,
    PROCESSED,
    DEAD_LETTER
}
