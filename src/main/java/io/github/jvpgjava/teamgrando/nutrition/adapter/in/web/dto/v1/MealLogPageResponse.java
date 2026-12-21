package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.util.List;

public record MealLogPageResponse(
        List<MealLogResponse> items, String nextCursor, boolean hasMore) {}
