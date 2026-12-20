package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.util.List;

public record TrainingAssignmentPageResponse(
        List<TrainingAssignmentResponse> items, String nextCursor, boolean hasMore) {}
