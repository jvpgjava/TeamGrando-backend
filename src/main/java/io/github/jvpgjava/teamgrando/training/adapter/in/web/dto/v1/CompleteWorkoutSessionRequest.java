package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CompleteWorkoutSessionRequest(Instant finishedAt, @Size(max = 1000) String notes) {}
