package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScan;
import java.util.Optional;
import java.util.UUID;

public interface LabelScanRepository {

    Optional<LabelScan> findById(UUID id);

    Optional<LabelScan> findByIdForUpdate(UUID id);

    Optional<LabelScan> findByStudentAndIdempotencyKey(UUID studentId, UUID idempotencyKey);

    LabelScan insert(LabelScan scan);

    LabelScan update(LabelScan scan);
}
