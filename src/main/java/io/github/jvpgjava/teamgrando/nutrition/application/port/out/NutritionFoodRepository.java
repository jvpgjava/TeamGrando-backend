package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutritionFood;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NutritionFoodRepository {

    Optional<NutritionFood> findById(UUID id);

    List<NutritionFood> searchPage(
            UUID requesterId, String query, String cursorName, UUID cursorId, int limitPlusOne);

    NutritionFood insert(NutritionFood food);
}
