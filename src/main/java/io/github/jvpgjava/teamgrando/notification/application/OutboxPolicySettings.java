package io.github.jvpgjava.teamgrando.notification.application;

import java.time.Duration;

public record OutboxPolicySettings(
        int batchSize, Duration leaseDuration, int maxAttempts, Duration baseBackoff) {}
