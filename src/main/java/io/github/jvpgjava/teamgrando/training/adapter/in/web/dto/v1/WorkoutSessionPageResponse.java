package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.util.List;

public record WorkoutSessionPageResponse(
        List<WorkoutSessionResponse> items, String nextCursor, boolean hasMore) {}
