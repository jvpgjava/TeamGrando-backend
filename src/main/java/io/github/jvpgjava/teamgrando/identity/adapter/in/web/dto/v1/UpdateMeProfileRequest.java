package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;

public record UpdateMeProfileRequest(
        @Size(min = 1, max = 120) String displayName,
        @Size(min = 2, max = 16) String locale,
        @Size(min = 2, max = 64) String timezone) {}
