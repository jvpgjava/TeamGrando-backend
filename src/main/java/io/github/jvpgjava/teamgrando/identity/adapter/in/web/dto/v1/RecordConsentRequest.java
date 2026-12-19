package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RecordConsentRequest(
        @NotBlank @Size(max = 32) String policyVersion,
        @NotNull ConsentPurpose purpose,
        @NotNull ConsentChoice choice) {}
