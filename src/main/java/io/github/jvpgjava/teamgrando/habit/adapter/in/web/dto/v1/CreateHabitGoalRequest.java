package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateHabitGoalRequest(
        @NotNull UUID templateId,
        @Size(max = 140) String title,
        @NotBlank @Size(max = 64) String timezone,
        @NotNull LocalDate startDate,
        LocalDate endDate) {}
