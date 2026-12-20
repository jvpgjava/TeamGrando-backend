package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseUnit;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcExerciseRepository implements ExerciseRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, name, muscle_group, modality, unit, instructions,
                   accessibility_caption, media_source, media_license, media_asset_id,
                   media_required, archived, archived_at, created_by, created_at,
                   updated_at, version
            FROM training_exercise
            """;

    private final JdbcClient jdbc;

    public JdbcExerciseRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Exercise> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Map<UUID, Exercise> findAllByIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<Exercise> list =
                jdbc.sql(BASE_SELECT + " WHERE id IN (:ids)")
                        .param("ids", ids)
                        .query(this::mapRow)
                        .list();
        Map<UUID, Exercise> map = new LinkedHashMap<>();
        for (Exercise exercise : list) {
            map.put(exercise.id(), exercise);
        }
        return map;
    }

    @Override
    public List<Exercise> findPage(
            String muscleGroup,
            ExerciseModality modality,
            boolean includeArchived,
            String searchQuery,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1 = 1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        if (!includeArchived) {
            sql.append(" AND archived = FALSE ");
        }
        if (muscleGroup != null) {
            sql.append(" AND LOWER(muscle_group) = LOWER(:muscleGroup) ");
            params.put("muscleGroup", muscleGroup);
        }
        if (modality != null) {
            sql.append(" AND modality = :modality ");
            params.put("modality", modality.name());
        }
        if (searchQuery != null) {
            sql.append(" AND LOWER(name) LIKE LOWER(:searchQuery) ");
            params.put("searchQuery", "%" + searchQuery + "%");
        }
        if (cursorCreatedAt != null && cursorId != null) {
            sql.append(
                    " AND (created_at < :cursorCreatedAt OR (created_at = :cursorCreatedAt AND id"
                            + " < :cursorId)) ");
            params.put("cursorCreatedAt", toOffset(cursorCreatedAt));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit ");
        params.put("limit", limitPlusOne);

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    @Override
    public Exercise insert(Exercise exercise) {
        jdbc.sql(
                        """
                        INSERT INTO training_exercise (
                            id, name, muscle_group, modality, unit, instructions,
                            accessibility_caption, media_source, media_license, media_asset_id,
                            media_required, archived, archived_at, created_by, created_at,
                            updated_at, version
                        ) VALUES (
                            :id, :name, :muscleGroup, :modality, :unit, :instructions,
                            :accessibilityCaption, :mediaSource, :mediaLicense, :mediaAssetId,
                            :mediaRequired, :archived, :archivedAt, :createdBy, :createdAt,
                            :updatedAt, :version
                        )
                        """)
                .param("id", exercise.id())
                .param("name", exercise.name())
                .param("muscleGroup", exercise.muscleGroup())
                .param("modality", exercise.modality().name())
                .param("unit", exercise.unit().name())
                .param("instructions", exercise.instructions())
                .param("accessibilityCaption", exercise.accessibilityCaption())
                .param("mediaSource", exercise.mediaSource())
                .param("mediaLicense", exercise.mediaLicense())
                .param("mediaAssetId", exercise.mediaAssetId())
                .param("mediaRequired", exercise.mediaRequired())
                .param("archived", exercise.archived())
                .param("archivedAt", toOffset(exercise.archivedAt()))
                .param("createdBy", exercise.createdBy())
                .param("createdAt", toOffset(exercise.createdAt()))
                .param("updatedAt", toOffset(exercise.updatedAt()))
                .param("version", exercise.version())
                .update();
        return exercise;
    }

    @Override
    public Exercise updateCheckingVersion(Exercise exercise, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE training_exercise
                                SET name = :name,
                                    muscle_group = :muscleGroup,
                                    modality = :modality,
                                    unit = :unit,
                                    instructions = :instructions,
                                    accessibility_caption = :accessibilityCaption,
                                    media_source = :mediaSource,
                                    media_license = :mediaLicense,
                                    media_asset_id = :mediaAssetId,
                                    media_required = :mediaRequired,
                                    archived = :archived,
                                    archived_at = :archivedAt,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("name", exercise.name())
                        .param("muscleGroup", exercise.muscleGroup())
                        .param("modality", exercise.modality().name())
                        .param("unit", exercise.unit().name())
                        .param("instructions", exercise.instructions())
                        .param("accessibilityCaption", exercise.accessibilityCaption())
                        .param("mediaSource", exercise.mediaSource())
                        .param("mediaLicense", exercise.mediaLicense())
                        .param("mediaAssetId", exercise.mediaAssetId())
                        .param("mediaRequired", exercise.mediaRequired())
                        .param("archived", exercise.archived())
                        .param("archivedAt", toOffset(exercise.archivedAt()))
                        .param("updatedAt", toOffset(exercise.updatedAt()))
                        .param("id", exercise.id())
                        .param("expectedVersion", expectedVersion)
                        .update();
        if (updated == 0) {
            throw new TrainingException(
                    ErrorCode.STALE_VERSION,
                    "Versão do exercício desatualizada. Recarregue antes de salvar.");
        }
        exercise.setVersion(expectedVersion + 1);
        return exercise;
    }

    private Exercise mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime archivedAt = rs.getObject("archived_at", OffsetDateTime.class);
        return new Exercise(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("muscle_group"),
                ExerciseModality.valueOf(rs.getString("modality")),
                ExerciseUnit.valueOf(rs.getString("unit")),
                rs.getString("instructions"),
                rs.getString("accessibility_caption"),
                rs.getString("media_source"),
                rs.getString("media_license"),
                rs.getObject("media_asset_id", UUID.class),
                rs.getBoolean("media_required"),
                rs.getBoolean("archived"),
                archivedAt != null ? archivedAt.toInstant() : null,
                rs.getObject("created_by", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
