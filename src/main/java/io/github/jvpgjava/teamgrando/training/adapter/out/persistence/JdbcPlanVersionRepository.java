package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.application.port.out.PlanVersionRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPlanVersionRepository implements PlanVersionRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, plan_id, version_number, status, title_snapshot, description_snapshot,
                   publish_idempotency_key, published_at, created_by, created_at, updated_at, version
            FROM training_plan_version
            """;

    private final JdbcClient jdbc;

    public JdbcPlanVersionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PlanVersion> findById(UUID id) {
        Optional<VersionHeader> header =
                jdbc.sql(BASE_SELECT + " WHERE id = :id")
                        .param("id", id)
                        .query(this::mapHeader)
                        .optional();
        return header.map(h -> hydrateAll(List.of(h)).get(h.id()));
    }

    @Override
    public Map<UUID, PlanVersion> findAllByIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<VersionHeader> headers =
                jdbc.sql(BASE_SELECT + " WHERE id IN (:ids)")
                        .param("ids", ids)
                        .query(this::mapHeader)
                        .list();
        return hydrateAll(headers);
    }

    @Override
    public Optional<PlanVersion> findDraftByPlanId(UUID planId) {
        Optional<VersionHeader> header =
                jdbc.sql(BASE_SELECT + " WHERE plan_id = :planId AND status = 'DRAFT'")
                        .param("planId", planId)
                        .query(this::mapHeader)
                        .optional();
        return header.map(h -> hydrateAll(List.of(h)).get(h.id()));
    }

    @Override
    public Optional<PlanVersion> findByPlanIdAndPublishIdempotencyKey(
            UUID planId, UUID idempotencyKey) {
        Optional<VersionHeader> header =
                jdbc.sql(
                                BASE_SELECT
                                        + " WHERE plan_id = :planId AND publish_idempotency_key ="
                                        + " :idempotencyKey")
                        .param("planId", planId)
                        .param("idempotencyKey", idempotencyKey)
                        .query(this::mapHeader)
                        .optional();
        return header.map(h -> hydrateAll(List.of(h)).get(h.id()));
    }

    @Override
    public int findMaxPublishedVersionNumber(UUID planId) {
        Integer max =
                jdbc.sql(
                                """
                                SELECT COALESCE(MAX(version_number), 0)
                                FROM training_plan_version
                                WHERE plan_id = :planId AND status IN ('PUBLISHED', 'ARCHIVED')
                                """)
                        .param("planId", planId)
                        .query(Integer.class)
                        .single();
        return max != null ? max : 0;
    }

    @Override
    public List<PlanVersion> findPublishedSummariesByPlanIds(Collection<UUID> planIds) {
        if (planIds == null || planIds.isEmpty()) {
            return List.of();
        }
        List<VersionHeader> headers =
                jdbc.sql(BASE_SELECT + " WHERE plan_id IN (:planIds)")
                        .param("planIds", planIds)
                        .query(this::mapHeader)
                        .list();
        return headers.stream().map(h -> h.toPlanVersion(List.of())).toList();
    }

    @Override
    public PlanVersion insert(PlanVersion version) {
        jdbc.sql(
                        """
                        INSERT INTO training_plan_version (
                            id, plan_id, version_number, status, title_snapshot, description_snapshot,
                            publish_idempotency_key, published_at, created_by, created_at,
                            updated_at, version
                        ) VALUES (
                            :id, :planId, :versionNumber, :status, :titleSnapshot, :descriptionSnapshot,
                            :publishIdempotencyKey, :publishedAt, :createdBy, :createdAt,
                            :updatedAt, :version
                        )
                        """)
                .param("id", version.id())
                .param("planId", version.planId())
                .param("versionNumber", version.versionNumber())
                .param("status", version.status().name())
                .param("titleSnapshot", version.titleSnapshot())
                .param("descriptionSnapshot", version.descriptionSnapshot())
                .param("publishIdempotencyKey", version.publishIdempotencyKey())
                .param("publishedAt", toOffset(version.publishedAt()))
                .param("createdBy", version.createdBy())
                .param("createdAt", toOffset(version.createdAt()))
                .param("updatedAt", toOffset(version.updatedAt()))
                .param("version", version.version())
                .update();
        insertDaysAndExercises(version.id(), version.days());
        return version;
    }

    @Override
    public PlanVersion updateDraftCheckingVersion(PlanVersion draft, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE training_plan_version
                                SET title_snapshot = :titleSnapshot,
                                    description_snapshot = :descriptionSnapshot,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND status = 'DRAFT' AND version = :expectedVersion
                                """)
                        .param("titleSnapshot", draft.titleSnapshot())
                        .param("descriptionSnapshot", draft.descriptionSnapshot())
                        .param("updatedAt", toOffset(draft.updatedAt()))
                        .param("id", draft.id())
                        .param("expectedVersion", expectedVersion)
                        .update();
        if (updated == 0) {
            throw new TrainingException(
                    ErrorCode.STALE_VERSION,
                    "Versão do rascunho desatualizada. Recarregue antes de salvar.");
        }
        jdbc.sql("DELETE FROM training_plan_day WHERE plan_version_id = :versionId")
                .param("versionId", draft.id())
                .update();
        insertDaysAndExercises(draft.id(), draft.days());
        draft.setVersion(expectedVersion + 1);
        return draft;
    }

    private void insertDaysAndExercises(UUID versionId, List<PlanDay> days) {
        for (PlanDay day : days) {
            jdbc.sql(
                            """
                            INSERT INTO training_plan_day (id, plan_version_id, ordinal, name, notes)
                            VALUES (:id, :planVersionId, :ordinal, :name, :notes)
                            """)
                    .param("id", day.id())
                    .param("planVersionId", versionId)
                    .param("ordinal", day.ordinal())
                    .param("name", day.name())
                    .param("notes", day.notes())
                    .update();
            for (PrescribedExercise ex : day.exercises()) {
                jdbc.sql(
                                """
                                INSERT INTO training_prescribed_exercise (
                                    id, plan_day_id, exercise_id, ordinal, target_sets,
                                    rep_min, rep_max, duration_seconds, rest_seconds,
                                    load_hint, notes
                                ) VALUES (
                                    :id, :planDayId, :exerciseId, :ordinal, :targetSets,
                                    :repMin, :repMax, :durationSeconds, :restSeconds,
                                    :loadHint, :notes
                                )
                                """)
                        .param("id", ex.id())
                        .param("planDayId", day.id())
                        .param("exerciseId", ex.exerciseId())
                        .param("ordinal", ex.ordinal())
                        .param("targetSets", ex.targetSets())
                        .param("repMin", ex.repMin())
                        .param("repMax", ex.repMax())
                        .param("durationSeconds", ex.durationSeconds())
                        .param("restSeconds", ex.restSeconds())
                        .param("loadHint", ex.loadHint())
                        .param("notes", ex.notes())
                        .update();
            }
        }
    }

    private Map<UUID, PlanVersion> hydrateAll(List<VersionHeader> headers) {
        if (headers.isEmpty()) {
            return Map.of();
        }
        List<UUID> versionIds = headers.stream().map(VersionHeader::id).toList();
        List<DayRow> dayRows =
                jdbc.sql(
                                """
                                SELECT id, plan_version_id, ordinal, name, notes
                                FROM training_plan_day
                                WHERE plan_version_id IN (:versionIds)
                                ORDER BY plan_version_id, ordinal ASC
                                """)
                        .param("versionIds", versionIds)
                        .query(this::mapDayRow)
                        .list();

        Map<UUID, List<PrescribedExercise>> exercisesByDayId = new LinkedHashMap<>();
        if (!dayRows.isEmpty()) {
            List<UUID> dayIds = dayRows.stream().map(DayRow::id).toList();
            List<PrescribedRow> prescribedRows =
                    jdbc.sql(
                                    """
                                    SELECT id, plan_day_id, exercise_id, ordinal, target_sets,
                                           rep_min, rep_max, duration_seconds, rest_seconds,
                                           load_hint, notes
                                    FROM training_prescribed_exercise
                                    WHERE plan_day_id IN (:dayIds)
                                    ORDER BY plan_day_id, ordinal ASC
                                    """)
                            .param("dayIds", dayIds)
                            .query(this::mapPrescribedRow)
                            .list();
            for (PrescribedRow row : prescribedRows) {
                exercisesByDayId
                        .computeIfAbsent(row.planDayId(), ignored -> new ArrayList<>())
                        .add(row.prescribedExercise());
            }
        }

        Map<UUID, List<PlanDay>> daysByVersionId = new LinkedHashMap<>();
        for (DayRow day : dayRows) {
            List<PrescribedExercise> dayExercises =
                    exercisesByDayId.getOrDefault(day.id(), List.of());
            daysByVersionId
                    .computeIfAbsent(day.planVersionId(), ignored -> new ArrayList<>())
                    .add(
                            new PlanDay(
                                    day.id(),
                                    day.ordinal(),
                                    day.name(),
                                    day.notes(),
                                    dayExercises));
        }

        Map<UUID, PlanVersion> result = new LinkedHashMap<>();
        for (VersionHeader header : headers) {
            List<PlanDay> days = daysByVersionId.getOrDefault(header.id(), List.of());
            result.put(header.id(), header.toPlanVersion(days));
        }
        return result;
    }

    private VersionHeader mapHeader(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime publishedAt = rs.getObject("published_at", OffsetDateTime.class);
        return new VersionHeader(
                rs.getObject("id", UUID.class),
                rs.getObject("plan_id", UUID.class),
                rs.getInt("version_number"),
                PlanVersionStatus.valueOf(rs.getString("status")),
                rs.getString("title_snapshot"),
                rs.getString("description_snapshot"),
                rs.getObject("publish_idempotency_key", UUID.class),
                publishedAt != null ? publishedAt.toInstant() : null,
                rs.getObject("created_by", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private DayRow mapDayRow(ResultSet rs, int rowNum) throws SQLException {
        return new DayRow(
                rs.getObject("id", UUID.class),
                rs.getObject("plan_version_id", UUID.class),
                rs.getInt("ordinal"),
                rs.getString("name"),
                rs.getString("notes"));
    }

    private PrescribedRow mapPrescribedRow(ResultSet rs, int rowNum) throws SQLException {
        return new PrescribedRow(
                rs.getObject("plan_day_id", UUID.class),
                new PrescribedExercise(
                        rs.getObject("id", UUID.class),
                        rs.getObject("exercise_id", UUID.class),
                        rs.getInt("ordinal"),
                        rs.getInt("target_sets"),
                        rs.getObject("rep_min", Integer.class),
                        rs.getObject("rep_max", Integer.class),
                        rs.getObject("duration_seconds", Integer.class),
                        rs.getObject("rest_seconds", Integer.class),
                        rs.getString("load_hint"),
                        rs.getString("notes")));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }

    private record VersionHeader(
            UUID id,
            UUID planId,
            int versionNumber,
            PlanVersionStatus status,
            String titleSnapshot,
            String descriptionSnapshot,
            UUID publishIdempotencyKey,
            Instant publishedAt,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        PlanVersion toPlanVersion(List<PlanDay> days) {
            return new PlanVersion(
                    id,
                    planId,
                    versionNumber,
                    status,
                    titleSnapshot,
                    descriptionSnapshot,
                    publishIdempotencyKey,
                    publishedAt,
                    createdBy,
                    createdAt,
                    updatedAt,
                    version,
                    days);
        }
    }

    private record DayRow(UUID id, UUID planVersionId, int ordinal, String name, String notes) {}

    private record PrescribedRow(UUID planDayId, PrescribedExercise prescribedExercise) {}
}
