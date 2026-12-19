package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;

public record LogoutRequest(@Size(max = 256) String refreshToken) {}
