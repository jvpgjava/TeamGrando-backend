package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreatePrivacyRequest(
        @NotNull PrivacyRequestType requestType, @Size(max = 240) String reason) {}
