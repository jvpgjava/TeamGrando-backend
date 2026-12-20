package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CorrectWorkoutSessionRequest(
        @NotBlank @Size(max = 500) String reason,
        @NotEmpty List<@Valid SetCorrectionRequest> corrections,
        Long version) {}
