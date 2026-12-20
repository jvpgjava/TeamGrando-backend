package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PlanDayRequest(
        int ordinal,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String notes,
        @NotNull List<@Valid PrescribedExerciseRequest> exercises) {}
