package io.github.jvpgjava.teamgrando.bootstrap.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.outbox")
public record OutboxProperties(
        @DefaultValue("20") int batchSize,
        @DefaultValue("60s") Duration leaseDuration,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("5s") Duration baseBackoff,
        @DefaultValue("true") boolean pollEnabled,
        @DefaultValue("5000") long pollDelayMs) {}
