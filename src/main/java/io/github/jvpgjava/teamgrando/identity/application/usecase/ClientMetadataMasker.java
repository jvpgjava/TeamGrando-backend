package io.github.jvpgjava.teamgrando.identity.application.usecase;

final class ClientMetadataMasker {

    private ClientMetadataMasker() {}

    static String maskIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return "unknown";
        }
        String trimmed = ip.trim();
        int lastDot = trimmed.lastIndexOf('.');
        if (lastDot > 0) {
            return trimmed.substring(0, lastDot) + ".xxx";
        }
        int lastColon = trimmed.lastIndexOf(':');
        if (lastColon > 0) {
            return trimmed.substring(0, lastColon) + ":xxxx";
        }
        return "masked";
    }

    static String maskUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "unknown";
        }
        String sanitized = userAgent.replaceAll("[\\r\\n\\t]", " ").trim();
        return sanitized.length() <= 80 ? sanitized : sanitized.substring(0, 80);
    }
}
