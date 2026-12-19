package io.github.jvpgjava.teamgrando.identity.adapter.in.web.support;

import java.util.List;

public record AuthCookieSettings(
        String refreshName,
        String csrfName,
        String csrfHeaderName,
        String path,
        boolean secure,
        String sameSite,
        List<String> allowedOrigins) {}
