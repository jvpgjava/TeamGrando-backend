package io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ProgressionSeriesPointResponse(
        UUID sessionId,
        LocalDate date,
        int validSets,
        int missingLoadSets,
        BigDecimal volumeKg,
        BigDecimal topLoadKg,
        Integer topLoadReps,
        Integer maxReps,
        BigDecimal maxRepsLoadKg,
        Integer maxDurationSeconds) {}
