package io.github.jvpgjava.teamgrando.game.application.port.out;

import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRule;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameRuleRepository {

    List<GameRule> findAll();

    Optional<GameRule> findById(UUID id);

    Optional<GameRule> findActiveByEventType(GameEventType eventType);

    int findMaxVersionNumber(GameEventType eventType);

    GameRule insert(GameRule rule);

    GameRule update(GameRule rule);
}
