package io.github.jvpgjava.teamgrando.season.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CloseSeasonResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.MySeasonStatusResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.RankTierRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.RankTierResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.RankingPageResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonParticipationResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonResponse;
import io.github.jvpgjava.teamgrando.season.application.port.in.SeasonUseCase;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import io.github.jvpgjava.teamgrando.season.domain.model.RankTier;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonParticipation;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class SeasonHttpMapper {

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new SeasonException(
                    ErrorCode.PRECONDITION_REQUIRED,
                    "Cabeçalho If-Match é obrigatório para esta atualização.");
        }
        String cleaned = ifMatchHeader.trim();
        if (cleaned.startsWith("W/")) {
            cleaned = cleaned.substring(2).trim();
        }
        if (cleaned.startsWith("\"") && cleaned.endsWith("\"") && cleaned.length() >= 2) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        try {
            return Long.parseLong(cleaned);
        } catch (NumberFormatException ex) {
            throw new SeasonException(
                    ErrorCode.PRECONDITION_REQUIRED, "Cabeçalho If-Match possui formato inválido.");
        }
    }

    public String resolveTraceId(HttpServletRequest request) {
        Object attr = request != null ? request.getAttribute("traceId") : null;
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request != null ? request.getHeader("X-Request-Id") : null;
        return header != null && !header.isBlank() ? header : "none";
    }

    public List<SeasonUseCase.TierInput> toTierInputs(List<RankTierRequest> requests) {
        if (requests == null) {
            return null;
        }
        return requests.stream()
                .map(r ->
                        new SeasonUseCase.TierInput(
                                r.ordinal(), r.name(), r.minScore(), r.rewardGc()))
                .toList();
    }

    public RankTierResponse toTierResponse(RankTier t) {
        return new RankTierResponse(t.id(), t.ordinal(), t.name(), t.minScore(), t.rewardGc());
    }

    public SeasonResponse toSeasonResponse(SeasonPeriod p) {
        return new SeasonResponse(
                p.id(),
                p.code(),
                p.title(),
                p.startAt(),
                p.endAt(),
                p.timezone(),
                p.reviewWindowHours(),
                p.reviewWindowEndsAt(),
                p.ruleVersion(),
                p.rewardPolicy().name(),
                p.status().name(),
                p.closedAt(),
                p.createdAt(),
                p.version(),
                p.tiers().stream().map(this::toTierResponse).toList());
    }

    public SeasonParticipationResponse toParticipationResponse(SeasonParticipation p) {
        return new SeasonParticipationResponse(
                p.seasonId(),
                p.studentId(),
                p.displayHandle(),
                p.optedIn(),
                p.optedInAt(),
                p.updatedAt());
    }

    public MySeasonStatusResponse toMyStatusResponse(SeasonUseCase.MySeasonStatusView v) {
        return new MySeasonStatusResponse(
                v.season().id(),
                v.season().code(),
                v.season().title(),
                v.season().status().name(),
                v.optedIn(),
                v.displayHandle(),
                v.points(),
                v.level(),
                v.tierName(),
                v.nextTierName(),
                v.nextTierMinScore(),
                v.denseRank(),
                v.rewardGcAwarded());
    }

    public RankingPageResponse toRankingPageResponse(SeasonUseCase.RankingPageResult page) {
        return new RankingPageResponse(
                page.seasonId(),
                page.status().name(),
                page.snapshotFrozen(),
                page.items().stream()
                        .map(e ->
                                new RankingPageResponse.RankingEntryDto(
                                        e.denseRank(),
                                        e.studentId(),
                                        e.displayHandle(),
                                        e.level(),
                                        e.tierName(),
                                        e.points()))
                        .toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public CloseSeasonResponse toCloseSeasonResponse(SeasonUseCase.CloseSeasonResult r) {
        return new CloseSeasonResponse(
                toSeasonResponse(r.season()),
                r.snapshotCount(),
                r.rewardsGrantedCount(),
                r.idempotentReplay());
    }
}
