package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import java.util.List;

public record HabitCheckinPageResponse(
        List<HabitCheckinResponse> items, String nextCursor, boolean hasMore) {}
