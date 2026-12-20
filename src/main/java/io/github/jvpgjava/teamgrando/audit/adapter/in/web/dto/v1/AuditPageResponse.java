package io.github.jvpgjava.teamgrando.audit.adapter.in.web.dto.v1;

import java.util.List;

public record AuditPageResponse(
        List<AuditEntryResponse> items, String nextCursor, boolean hasMore) {}
