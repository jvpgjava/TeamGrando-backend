package io.github.jvpgjava.teamgrando.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.features")
public record GameFeatureProperties(boolean rewardsEnabled, boolean cashPrizesEnabled) {}
