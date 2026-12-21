package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.util.List;

public record FoodPageResponse(List<FoodResponse> items, String nextCursor, boolean hasMore) {}
