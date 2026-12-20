package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;

public record CancelWorkoutSessionRequest(@Size(max = 500) String reason) {}
