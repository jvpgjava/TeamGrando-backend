package io.github.jvpgjava.teamgrando.bootstrap.config.openapi;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.openapi")
public record OpenApiProperties(@DefaultValue("false") boolean enabled) {}
