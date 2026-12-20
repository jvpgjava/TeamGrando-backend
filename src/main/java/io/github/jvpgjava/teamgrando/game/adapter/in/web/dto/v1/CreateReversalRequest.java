package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateReversalRequest(
        @NotNull UUID sourceEntryId, long amount, @NotBlank @Size(max = 500) String reason) {}
