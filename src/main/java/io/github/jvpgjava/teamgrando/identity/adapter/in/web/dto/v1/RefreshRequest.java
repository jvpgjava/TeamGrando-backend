package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;

public record RefreshRequest(@Size(max = 256) String refreshToken) {}
