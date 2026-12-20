package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.util.List;

public record PlanPageResponse(
        List<PlanSummaryResponse> items, String nextCursor, boolean hasMore) {}
