package io.github.jvpgjava.teamgrando.game.application.port.out;

import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameBalance;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface GameBalanceRepository {

    Map<GameAssetType, GameBalance> findByStudentId(UUID studentId);

    GameBalance findOrCreate(UUID studentId, GameAssetType assetType, Instant now);

    GameBalance save(GameBalance balance);
}
