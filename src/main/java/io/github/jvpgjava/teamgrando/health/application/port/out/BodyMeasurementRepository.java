package io.github.jvpgjava.teamgrando.health.application.port.out;

import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BodyMeasurementRepository {

    Optional<BodyMeasurement> findActiveById(UUID id);

    List<BodyMeasurement> findActiveByStudentPage(
            UUID studentId,
            LocalDate fromDate,
            LocalDate toDate,
            Instant cursorTakenAt,
            UUID cursorId,
            int limitPlusOne);

    List<BodyMeasurement> findActiveByStudentDateRange(
            UUID studentId, LocalDate fromDate, LocalDate toDate);

    Optional<BodyMeasurement> findLatestActiveByStudent(UUID studentId);

    BodyMeasurement insert(BodyMeasurement measurement);

    BodyMeasurement updateCheckingVersion(BodyMeasurement measurement, long expectedVersion);
}
