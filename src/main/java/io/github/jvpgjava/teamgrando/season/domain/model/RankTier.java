package io.github.jvpgjava.teamgrando.season.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record RankTier(UUID id, int ordinal, String name, long minScore, long rewardGc) {

    public RankTier {
        Objects.requireNonNull(id, "id is required");
        if (ordinal < 1) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Ordem do elo deve ser >= 1.");
        }
        if (name == null || name.isBlank()) {
            throw new SeasonException(ErrorCode.UNPROCESSABLE_ENTITY, "Nome do elo é obrigatório.");
        }
        name = name.trim();
        if (name.length() > 80) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Nome do elo excede o limite de 80 caracteres.");
        }
        if (minScore < 0) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Pontuação mínima do elo deve ser >= 0.");
        }
        if (rewardGc < 0) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Recompensa em GC do elo deve ser >= 0.");
        }
    }

    public static List<RankTier> defaultThematicTiers() {
        return List.of(
                new RankTier(UUID.randomUUID(), 1, "Peso de Papel", 0L, 0L),
                new RankTier(UUID.randomUUID(), 2, "Anilha de Ferro", 100L, 0L),
                new RankTier(UUID.randomUUID(), 3, "Halter de Bronze", 250L, 0L),
                new RankTier(UUID.randomUUID(), 4, "Barra de Aço", 450L, 0L),
                new RankTier(UUID.randomUUID(), 5, "Supino de Prata", 700L, 0L),
                new RankTier(UUID.randomUUID(), 6, "Titã de Ouro", 1000L, 0L),
                new RankTier(UUID.randomUUID(), 7, "Lenda Grando", 1400L, 0L));
    }
}
