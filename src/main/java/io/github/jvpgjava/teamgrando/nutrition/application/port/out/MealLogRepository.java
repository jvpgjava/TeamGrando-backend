package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MealLogRepository {

    Optional<MealLog> findActiveById(UUID id);

    List<MealLog> findActiveByStudentPage(
            UUID studentId,
            LocalDate fromDate,
            LocalDate toDate,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne);

    List<MealLog> findActiveByStudentAndDate(UUID studentId, LocalDate date);

    MealLog insert(MealLog log);

    MealLog updateCheckingVersion(MealLog log, long expectedVersion);
}
