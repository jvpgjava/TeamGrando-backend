package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DietPlanRepository {

    Optional<DietPlan> findById(UUID id);

    Optional<DietPlan> findByIdForUpdate(UUID id);

    int nextVersionNumber(UUID studentId);

    List<DietPlan> findPublishedByStudent(UUID studentId);

    DietPlan insert(DietPlan plan);

    DietPlan update(DietPlan plan);
}
