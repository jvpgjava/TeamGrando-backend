package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record HabitGoalResponse(
        UUID id,
        UUID studentId,
        UUID templateId,
        String title,
        String frequency,
        String timezone,
        String proofPolicy,
        String status,
        LocalDate startDate,
        LocalDate endDate,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
