package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OpenAppealRequest(@NotBlank @Size(max = 500) String reason) {}
