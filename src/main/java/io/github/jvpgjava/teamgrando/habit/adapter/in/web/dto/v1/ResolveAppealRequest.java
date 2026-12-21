package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.habit.domain.model.AppealStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveAppealRequest(
        @NotNull AppealStatus decision, @NotBlank @Size(max = 500) String resolutionReason) {}
