package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.util.List;
import java.util.UUID;

public record PlanDayResponse(
        UUID id,
        int ordinal,
        String name,
        String notes,
        List<PrescribedExerciseResponse> exercises) {}
