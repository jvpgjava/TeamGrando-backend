package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdatePlanDraftRequest(
        @Size(max = 140) String title,
        @Size(max = 1000) String description,
        @NotNull List<@Valid PlanDayRequest> days) {}
