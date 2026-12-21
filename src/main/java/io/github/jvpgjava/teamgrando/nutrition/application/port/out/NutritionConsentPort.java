package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import java.util.Optional;
import java.util.UUID;

public interface NutritionConsentPort {

    boolean hasActiveHealthDataSharingConsent(UUID studentId);

    boolean studentExists(UUID studentId);

    Optional<String> findAccountTimezone(UUID accountId);
}
