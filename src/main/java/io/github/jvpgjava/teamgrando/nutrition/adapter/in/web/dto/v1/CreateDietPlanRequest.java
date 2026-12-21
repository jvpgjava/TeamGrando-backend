package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateDietPlanRequest(
        @NotNull UUID studentId,
        @NotBlank @Size(max = 64) String professionalRegistry,
        @NotBlank @Size(max = 160) String title,
        @Size(max = 1000) String notes,
        @NotNull LocalDate validFrom,
        LocalDate validTo,
        @NotEmpty List<@Valid DietItemRequest> items) {}
