package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DietPlanResponse(
        UUID id,
        UUID studentId,
        UUID nutritionistId,
        String professionalRegistry,
        String title,
        String notes,
        String source,
        int version,
        String status,
        LocalDate validFrom,
        LocalDate validTo,
        Instant publishedAt,
        Instant createdAt,
        List<DietItemResponse> items) {}
