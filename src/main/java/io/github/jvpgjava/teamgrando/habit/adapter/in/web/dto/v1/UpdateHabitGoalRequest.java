package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoalStatus;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateHabitGoalRequest(
        @Size(max = 140) String title,
        @Size(max = 64) String timezone,
        HabitGoalStatus status,
        LocalDate endDate,
        Boolean clearEndDate) {}
