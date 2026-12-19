package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AcceptInvitationRequest(
        @NotBlank @Size(max = 256) String token,
        @NotBlank @Size(min = 12, max = 128) String password,
        @Size(max = 120) String displayName,
        @NotBlank @Size(max = 32) String termsPolicyVersion,
        @NotBlank @Size(max = 32) String privacyPolicyVersion,
        @NotNull Boolean age18Confirmed) {}
