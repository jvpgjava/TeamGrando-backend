package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record ExerciseResponse(
        UUID id,
        String name,
        String muscleGroup,
        String modality,
        String unit,
        String instructions,
        String accessibilityCaption,
        String mediaSource,
        String mediaLicense,
        UUID mediaAssetId,
        boolean mediaRequired,
        boolean archived,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
