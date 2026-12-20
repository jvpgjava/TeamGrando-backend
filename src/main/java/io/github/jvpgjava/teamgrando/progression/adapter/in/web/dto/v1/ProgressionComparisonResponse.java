package io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProgressionComparisonResponse(
        String status,
        LocalDate baselineDate,
        LocalDate currentDate,
        BigDecimal loadDeltaKg,
        Integer repsDelta,
        Integer durationDeltaSeconds,
        BigDecimal volumeDeltaKg,
        String summary) {}
