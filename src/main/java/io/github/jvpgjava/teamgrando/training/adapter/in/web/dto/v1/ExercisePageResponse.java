package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.util.List;

public record ExercisePageResponse(
        List<ExerciseResponse> items, String nextCursor, boolean hasMore) {}
