package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import java.util.List;

public record RewardCatalogResponse(
        boolean rewardsEnabled, boolean cashPrizesEnabled, List<RewardProductResponse> items) {}
