package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record HabitCheckinResponse(
        UUID id,
        UUID goalId,
        UUID studentId,
        LocalDate localDate,
        String periodKey,
        UUID assetId,
        boolean duplicateHashSignal,
        boolean usedAccessibleAlternative,
        String note,
        String status,
        Instant submittedAt,
        Instant reviewedAt,
        Instant updatedAt,
        long version) {}
