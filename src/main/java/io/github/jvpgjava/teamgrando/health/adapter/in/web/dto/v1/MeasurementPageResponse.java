package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import java.util.List;

public record MeasurementPageResponse(
        List<MeasurementResponse> items, String nextCursor, boolean hasMore) {}
