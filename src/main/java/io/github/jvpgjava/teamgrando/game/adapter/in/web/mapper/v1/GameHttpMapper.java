package io.github.jvpgjava.teamgrando.game.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.GameLevelsResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.GameRuleResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.LedgerEntryResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.LedgerPageResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.ReversalResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.WalletResponse;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.game.domain.model.GameLedgerEntry;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRule;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class GameHttpMapper {

    public String resolveTraceId(HttpServletRequest request) {
        Object attr = request != null ? request.getAttribute("traceId") : null;
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request != null ? request.getHeader("X-Request-Id") : null;
        return header != null && !header.isBlank() ? header : "none";
    }

    public WalletResponse toWalletResponse(GameEconomyUseCase.WalletView v) {
        return new WalletResponse(
                v.studentId(),
                v.xp(),
                v.level(),
                v.highestLevelAchieved(),
                v.currentLevelMinXp(),
                v.nextLevelMinXp(),
                v.availableGc(),
                v.reservedGc(),
                v.debtGc(),
                v.seasonalPoints(),
                v.rewardsEnabled(),
                v.cashPrizesEnabled());
    }

    public LedgerEntryResponse toLedgerEntryResponse(GameLedgerEntry e) {
        return new LedgerEntryResponse(
                e.id(),
                e.assetType().name(),
                e.delta(),
                e.sourceType(),
                e.sourceId(),
                e.ruleVersion(),
                e.reversalOfEntryId(),
                e.reason(),
                e.effectiveDate(),
                e.effectiveAt(),
                e.createdAt());
    }

    public LedgerPageResponse toLedgerPageResponse(GameEconomyUseCase.LedgerPageResult page) {
        return new LedgerPageResponse(
                page.items().stream().map(this::toLedgerEntryResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public GameLevelsResponse toLevelsResponse(GameEconomyUseCase.LevelsCatalogView v) {
        return new GameLevelsResponse(
                v.policyVersion(),
                v.levelUpBonusGc(),
                v.rewardsEnabled(),
                v.cashPrizesEnabled(),
                v.levels().stream()
                        .map(t ->
                                new GameLevelsResponse.LevelThresholdItem(
                                        t.level(), t.minXp(), t.nextLevelXp(), t.levelUpBonusGc()))
                        .toList());
    }

    public GameRuleResponse toRuleResponse(GameRule r) {
        return new GameRuleResponse(
                r.id(),
                r.eventType().name(),
                r.versionNumber(),
                r.status().name(),
                r.xpDelta(),
                r.psDelta(),
                r.gcDelta(),
                r.dailyCap(),
                r.activeFrom(),
                r.description(),
                r.createdAt(),
                r.activatedAt());
    }

    public ReversalResponse toReversalResponse(GameEconomyUseCase.ReversalResult r) {
        return new ReversalResponse(
                toLedgerEntryResponse(r.reversalEntry()),
                r.previousLevel(),
                r.currentLevel(),
                r.availableBalance(),
                r.debtBalance());
    }
}
