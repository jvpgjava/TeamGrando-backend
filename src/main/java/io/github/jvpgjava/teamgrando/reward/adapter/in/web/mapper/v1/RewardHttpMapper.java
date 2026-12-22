package io.github.jvpgjava.teamgrando.reward.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionPageResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RewardCatalogResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RewardProductResponse;
import io.github.jvpgjava.teamgrando.reward.application.port.in.RewardUseCase;
import io.github.jvpgjava.teamgrando.reward.domain.exception.RewardException;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class RewardHttpMapper {

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new RewardException(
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
            throw new RewardException(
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

    public RewardProductResponse toProductResponse(RewardProduct p) {
        return new RewardProductResponse(
                p.id(),
                p.code(),
                p.title(),
                p.description(),
                p.kind().name(),
                p.priceGc(),
                p.stockAvailable(),
                p.stockReserved(),
                p.perStudentLimit(),
                p.policyVersion(),
                p.status().name(),
                p.validFrom(),
                p.validTo(),
                p.createdAt(),
                p.updatedAt(),
                p.version());
    }

    public RewardCatalogResponse toCatalogResponse(RewardUseCase.CatalogView view) {
        return new RewardCatalogResponse(
                view.rewardsEnabled(),
                view.cashPrizesEnabled(),
                view.items().stream().map(this::toProductResponse).toList());
    }

    public RedemptionResponse toRedemptionResponse(RewardRedemption r) {
        return new RedemptionResponse(
                r.id(),
                r.studentId(),
                r.productId(),
                r.productCodeSnapshot(),
                r.productTitleSnapshot(),
                r.productKindSnapshot().name(),
                r.policyVersionSnapshot(),
                r.quantity(),
                r.unitPriceGcSnapshot(),
                r.totalCostGcSnapshot(),
                r.status().name(),
                r.decisionReason(),
                r.fulfillmentRefMasked(),
                r.decidedBy(),
                r.createdAt(),
                r.updatedAt(),
                r.decidedAt(),
                r.fulfilledAt(),
                r.version());
    }

    public RedemptionPageResponse toPageResponse(RewardUseCase.RedemptionPageResult page) {
        return new RedemptionPageResponse(
                page.items().stream().map(this::toRedemptionResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }
}
