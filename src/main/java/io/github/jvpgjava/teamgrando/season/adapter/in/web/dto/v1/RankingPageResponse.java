package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import java.util.List;
import java.util.UUID;

public record RankingPageResponse(
        UUID seasonId,
        String status,
        boolean snapshotFrozen,
        List<RankingEntryDto> items,
        String nextCursor,
        boolean hasMore) {

    public record RankingEntryDto(
            int rank,
            UUID studentId,
            String displayHandle,
            int level,
            String tierName,
            long points) {}
}
