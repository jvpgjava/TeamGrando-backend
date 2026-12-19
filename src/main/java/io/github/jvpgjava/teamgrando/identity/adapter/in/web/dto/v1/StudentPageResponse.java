package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.util.List;

public record StudentPageResponse(
        List<StudentSummaryResponse> items, String nextCursor, boolean hasMore) {}
