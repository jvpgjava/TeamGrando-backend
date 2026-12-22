package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import java.util.UUID;

public record RankTierResponse(UUID id, int ordinal, String name, long minScore, long rewardGc) {}
