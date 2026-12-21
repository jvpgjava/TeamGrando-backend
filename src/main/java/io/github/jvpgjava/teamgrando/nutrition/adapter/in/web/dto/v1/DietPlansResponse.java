package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.util.List;

public record DietPlansResponse(
        boolean dietPlansEnabled, boolean healthDataSharingGranted, List<DietPlanResponse> plans) {}
