package io.github.jvpgjava.teamgrando.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.media")
public record MediaProperties(
        @DefaultValue("") String root,
        @DefaultValue("10485760") long maxImageBytes,
        @DefaultValue("26214400") long maxDocumentBytes,
        @DefaultValue("104857600") long maxVideoBytes,
        @DefaultValue("262144000") long userQuotaBytes,
        @DefaultValue("30") int retentionDays,
        Scanner scanner) {

    public record Scanner(
            @DefaultValue("basic") String mode,
            @DefaultValue("127.0.0.1") String clamavHost,
            @DefaultValue("3310") int clamavPort,
            @DefaultValue("5000") int timeoutMs) {}
}
