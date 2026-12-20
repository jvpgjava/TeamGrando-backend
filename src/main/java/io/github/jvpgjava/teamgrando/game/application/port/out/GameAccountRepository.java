package io.github.jvpgjava.teamgrando.game.application.port.out;

import io.github.jvpgjava.teamgrando.game.domain.model.GameAccount;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface GameAccountRepository {

    Optional<GameAccount> findByStudentId(UUID studentId);

    GameAccount ensureAndLock(UUID studentId, Instant now);

    GameAccount update(GameAccount account);
}
