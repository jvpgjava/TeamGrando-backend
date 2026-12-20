package io.github.jvpgjava.teamgrando.notification.application.port.out;

import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationPreference;
import java.util.Optional;
import java.util.UUID;

public interface NotificationPreferenceRepository {

    Optional<NotificationPreference> findByAccountId(UUID accountId);

    NotificationPreference save(NotificationPreference preference);
}
