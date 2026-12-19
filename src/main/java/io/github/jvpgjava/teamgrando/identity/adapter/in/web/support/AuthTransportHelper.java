package io.github.jvpgjava.teamgrando.identity.adapter.in.web.support;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class AuthTransportHelper {

    public static final String CLIENT_TRANSPORT_HEADER = "X-Client-Transport";
    private static final String MOBILE_TRANSPORT_VALUE = "mobile";

    private final AuthCookieSettings cookieSettings;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthTransportHelper(AuthCookieSettings cookieSettings) {
        this.cookieSettings = cookieSettings;
    }

    public SessionTransport resolveTransport(HttpServletRequest request) {
        String header = request.getHeader(CLIENT_TRANSPORT_HEADER);
        if (header != null && MOBILE_TRANSPORT_VALUE.equalsIgnoreCase(header.trim())) {
            return SessionTransport.MOBILE_BODY;
        }
        return SessionTransport.WEB_COOKIE;
    }

    public void writeWebAuthCookies(
            HttpServletResponse response,
            String refreshToken,
            Instant refreshExpiresAt,
            Instant now) {
        long maxAgeSeconds = Math.max(0L, Duration.between(now, refreshExpiresAt).toSeconds());

        ResponseCookie refreshCookie =
                ResponseCookie.from(cookieSettings.refreshName(), refreshToken)
                        .httpOnly(true)
                        .secure(cookieSettings.secure())
                        .sameSite(cookieSettings.sameSite())
                        .path(cookieSettings.path())
                        .maxAge(maxAgeSeconds)
                        .build();

        String csrfToken = generateCsrfToken();
        ResponseCookie csrfCookie =
                ResponseCookie.from(cookieSettings.csrfName(), csrfToken)
                        .httpOnly(false)
                        .secure(cookieSettings.secure())
                        .sameSite(cookieSettings.sameSite())
                        .path("/")
                        .maxAge(maxAgeSeconds)
                        .build();

        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, csrfCookie.toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, private");
    }

    public void clearWebAuthCookies(HttpServletResponse response) {
        ResponseCookie clearRefresh =
                ResponseCookie.from(cookieSettings.refreshName(), "")
                        .httpOnly(true)
                        .secure(cookieSettings.secure())
                        .sameSite(cookieSettings.sameSite())
                        .path(cookieSettings.path())
                        .maxAge(0)
                        .build();

        ResponseCookie clearCsrf =
                ResponseCookie.from(cookieSettings.csrfName(), "")
                        .httpOnly(false)
                        .secure(cookieSettings.secure())
                        .sameSite(cookieSettings.sameSite())
                        .path("/")
                        .maxAge(0)
                        .build();

        response.addHeader(HttpHeaders.SET_COOKIE, clearRefresh.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, clearCsrf.toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, private");
    }

    public void enforceWebCookieCsrfAndOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        List<String> allowedOrigins = cookieSettings.allowedOrigins();
        if (origin == null
                || origin.isBlank()
                || allowedOrigins == null
                || !allowedOrigins.contains(origin.trim())) {
            throw new IdentityException(
                    ErrorCode.FORBIDDEN,
                    "Origem da requisição não autorizada para operação com cookie.");
        }

        String csrfCookieValue = readCookie(request, cookieSettings.csrfName());
        String csrfHeaderValue = request.getHeader(cookieSettings.csrfHeaderName());
        if (csrfCookieValue == null
                || csrfCookieValue.isBlank()
                || csrfHeaderValue == null
                || !constantTimeEquals(csrfCookieValue, csrfHeaderValue)) {
            throw new IdentityException(
                    ErrorCode.FORBIDDEN,
                    "Validação CSRF falhou para requisição baseada em cookie.");
        }
    }

    public String readRefreshCookie(HttpServletRequest request) {
        return readCookie(request, cookieSettings.refreshName());
    }

    public String resolveClientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    public static String resolveTraceId(HttpServletRequest request) {
        if (request == null) {
            return UUID.randomUUID().toString();
        }
        Object attribute = request.getAttribute(ApiSecurityConstants.REQUEST_ID_ATTRIBUTE);
        if (attribute instanceof String value && !value.isBlank()) {
            return value;
        }
        return UUID.randomUUID().toString();
    }

    private static String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private String generateCsrfToken() {
        byte[] bytes = new byte[24];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
