package io.github.jvpgjava.teamgrando.habit.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitAppealResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinPageResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitGoalResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitReviewResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitTemplateResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ResolveAppealResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ReviewResultResponse;
import io.github.jvpgjava.teamgrando.habit.application.port.in.HabitUseCase;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitAppeal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitCheckin;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitReview;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitTemplate;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class HabitHttpMapper {

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new HabitException(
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
            throw new HabitException(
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

    public HabitTemplateResponse toTemplateResponse(HabitTemplate t) {
        return new HabitTemplateResponse(
                t.id(),
                t.code(),
                t.title(),
                t.description(),
                t.frequency().name(),
                t.proofPolicy().name(),
                t.accessibleAlternative(),
                t.autoApprove(),
                t.active(),
                t.createdAt(),
                t.updatedAt());
    }

    public HabitGoalResponse toGoalResponse(HabitGoal g) {
        return new HabitGoalResponse(
                g.id(),
                g.studentId(),
                g.templateId(),
                g.title(),
                g.frequency().name(),
                g.timezone(),
                g.proofPolicy().name(),
                g.status().name(),
                g.startDate(),
                g.endDate(),
                g.createdAt(),
                g.updatedAt(),
                g.version());
    }

    public HabitCheckinResponse toCheckinResponse(HabitCheckin c) {
        return new HabitCheckinResponse(
                c.id(),
                c.goalId(),
                c.studentId(),
                c.localDate(),
                c.periodKey(),
                c.assetId(),
                c.duplicateHashSignal(),
                c.usedAccessibleAlternative(),
                c.note(),
                c.status().name(),
                c.submittedAt(),
                c.reviewedAt(),
                c.updatedAt(),
                c.version());
    }

    public HabitCheckinPageResponse toCheckinPageResponse(HabitUseCase.CheckinPageResult page) {
        return new HabitCheckinPageResponse(
                page.items().stream().map(this::toCheckinResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public HabitReviewResponse toReviewResponse(HabitReview r) {
        return new HabitReviewResponse(
                r.id(),
                r.checkinId(),
                r.reviewerId(),
                r.decision().name(),
                r.reason(),
                r.createdAt());
    }

    public ReviewResultResponse toReviewResultResponse(HabitUseCase.ReviewResult result) {
        return new ReviewResultResponse(
                toCheckinResponse(result.checkin()), toReviewResponse(result.review()));
    }

    public HabitAppealResponse toAppealResponse(HabitAppeal a) {
        return new HabitAppealResponse(
                a.id(),
                a.checkinId(),
                a.reviewId(),
                a.studentId(),
                a.reason(),
                a.status().name(),
                a.resolutionReason(),
                a.resolvedBy(),
                a.createdAt(),
                a.resolvedAt());
    }

    public ResolveAppealResponse toResolveAppealResponse(HabitUseCase.ResolveAppealResult result) {
        return new ResolveAppealResponse(
                toAppealResponse(result.appeal()), toCheckinResponse(result.checkin()));
    }
}
