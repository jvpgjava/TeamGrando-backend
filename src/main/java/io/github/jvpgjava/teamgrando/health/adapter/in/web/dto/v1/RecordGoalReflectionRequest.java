package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record RecordGoalReflectionRequest(
        LocalDate reflectionDate,
        @NotBlank @Size(max = 1000) String note,
        @Size(max = 32) String moodTag,
        Boolean requestNeutralCredit) {}
