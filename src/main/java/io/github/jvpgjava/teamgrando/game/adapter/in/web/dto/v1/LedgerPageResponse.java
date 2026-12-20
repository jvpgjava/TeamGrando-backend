package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import java.util.List;

public record LedgerPageResponse(
        List<LedgerEntryResponse> items, String nextCursor, boolean hasMore) {}
