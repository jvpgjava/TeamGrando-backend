package io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PersonalRecordsResponse(
        BigDecimal heaviestLoadKg,
        Integer heaviestLoadReps,
        LocalDate heaviestLoadDate,
        Integer maxReps,
        BigDecimal maxRepsLoadKg,
        LocalDate maxRepsDate,
        BigDecimal bestSessionVolumeKg,
        LocalDate bestSessionVolumeDate,
        Integer maxDurationSeconds,
        LocalDate maxDurationDate) {}
