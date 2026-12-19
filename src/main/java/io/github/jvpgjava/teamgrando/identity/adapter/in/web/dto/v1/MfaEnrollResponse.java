package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

public record MfaEnrollResponse(String secret, String otpauthUri) {}
