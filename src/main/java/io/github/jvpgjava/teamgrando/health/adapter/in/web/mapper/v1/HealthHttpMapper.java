package io.github.jvpgjava.teamgrando.health.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.GoalReflectionResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.HealthGoalResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.MeasurementPageResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.MeasurementResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.SharedHealthSummaryResponse;
import io.github.jvpgjava.teamgrando.health.application.port.in.HealthUseCase;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import io.github.jvpgjava.teamgrando.health.domain.model.GoalReflection;
import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class HealthHttpMapper {

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new HealthException(
                    ErrorCode.PRECONDITION_REQUIRED,
                    "Cabeçalho If-Match é obrigatório para esta operação.");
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
            throw new HealthException(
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

    public MeasurementResponse toMeasurementResponse(BodyMeasurement m) {
        return new MeasurementResponse(
                m.id(),
                m.studentId(),
                m.takenAt(),
                m.localDate(),
                m.timezone(),
                m.weightKg(),
                m.heightCm(),
                m.bodyFatPct(),
                m.leanMassKg(),
                m.waistCm(),
                m.method(),
                m.source().name(),
                m.sharedFields().stream().map(Enum::name).sorted().toList(),
                m.note(),
                m.createdAt(),
                m.updatedAt(),
                m.version());
    }

    public MeasurementPageResponse toMeasurementPageResponse(
            HealthUseCase.MeasurementPageResult page) {
        return new MeasurementPageResponse(
                page.items().stream().map(this::toMeasurementResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public HealthGoalResponse toGoalResponse(PrivateHealthGoal g) {
        return new HealthGoalResponse(
                g.id(),
                g.studentId(),
                g.kind().name(),
                g.title(),
                g.privateTargetValue(),
                g.unit(),
                g.status().name(),
                g.startDate(),
                g.targetDate(),
                g.note(),
                null,
                null,
                0L,
                null,
                g.createdAt(),
                g.updatedAt(),
                g.version());
    }

    public HealthGoalResponse toGoalProgressResponse(HealthUseCase.GoalProgressView v) {
        PrivateHealthGoal g = v.goal();
        return new HealthGoalResponse(
                g.id(),
                g.studentId(),
                g.kind().name(),
                g.title(),
                g.privateTargetValue(),
                g.unit(),
                g.status().name(),
                g.startDate(),
                g.targetDate(),
                g.note(),
                v.latestMeasuredValue(),
                v.latestMeasurementDate(),
                v.reflectionCount(),
                v.lastReflectionDate(),
                g.createdAt(),
                g.updatedAt(),
                g.version());
    }

    public GoalReflectionResponse toReflectionResponse(GoalReflection r) {
        return new GoalReflectionResponse(
                r.id(),
                r.goalId(),
                r.studentId(),
                r.reflectionDate(),
                r.note(),
                r.moodTag(),
                r.requestNeutralCredit(),
                r.createdAt());
    }

    public SharedHealthSummaryResponse toSharedSummaryResponse(
            HealthUseCase.SharedHealthSummaryView v) {
        return new SharedHealthSummaryResponse(
                v.studentId(),
                v.fromDate(),
                v.toDate(),
                v.sampleCount(),
                v.authorizedFieldsPresent().stream().map(Enum::name).sorted().toList(),
                v.points().stream()
                        .map(p ->
                                new SharedHealthSummaryResponse.SharedMeasurementPointDto(
                                        p.measurementId(),
                                        p.localDate(),
                                        p.takenAt(),
                                        p.method(),
                                        p.source().name(),
                                        p.sharedFields().stream().map(Enum::name).sorted().toList(),
                                        p.weightKg(),
                                        p.heightCm(),
                                        p.bodyFatPct(),
                                        p.leanMassKg(),
                                        p.waistCm()))
                        .toList());
    }
}
