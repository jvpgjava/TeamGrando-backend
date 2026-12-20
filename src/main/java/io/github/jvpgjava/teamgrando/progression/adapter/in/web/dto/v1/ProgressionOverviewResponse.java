package io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ProgressionOverviewResponse(
        UUID studentId,
        LocalDate from,
        LocalDate to,
        List<ExerciseProgressionResponse> exercises) {}
