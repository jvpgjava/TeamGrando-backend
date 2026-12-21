package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.habit.domain.model.HabitFrequency;
import io.github.jvpgjava.teamgrando.habit.domain.model.ProofPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateHabitTemplateRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 140) String title,
        @NotBlank @Size(max = 500) String description,
        @NotNull HabitFrequency frequency,
        @NotNull ProofPolicy proofPolicy,
        @Size(max = 300) String accessibleAlternative,
        Boolean autoApprove) {}
