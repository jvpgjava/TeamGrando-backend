package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import java.util.List;

public record RedemptionPageResponse(
        List<RedemptionResponse> items, String nextCursor, boolean hasMore) {}
