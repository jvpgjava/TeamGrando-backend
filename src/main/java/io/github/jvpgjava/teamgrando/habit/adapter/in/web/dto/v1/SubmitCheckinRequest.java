package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record SubmitCheckinRequest(
        LocalDate localDate,
        UUID assetId,
        Boolean usedAccessibleAlternative,
        @Size(max = 500) String note) {}
