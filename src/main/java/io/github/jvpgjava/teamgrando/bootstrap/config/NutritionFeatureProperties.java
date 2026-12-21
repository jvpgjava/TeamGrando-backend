package io.github.jvpgjava.teamgrando.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.nutrition")
public record NutritionFeatureProperties(boolean dietPlansEnabled, boolean aiLabelOcrEnabled) {}
