package io.github.jvpgjava.teamgrando.nutrition.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.nutrition.application.port.out.DietPlanRepository;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietItem;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlanSource;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlanStatus;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDietPlanRepository implements DietPlanRepository {

    private final JdbcClient jdbc;

    public JdbcDietPlanRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DietPlan> findById(UUID id) {
        Optional<PlanHeader> header =
                jdbc.sql("SELECT * FROM nutrition_diet_plan WHERE id = :id")
                        .param("id", id)
                        .query(JdbcDietPlanRepository::mapHeader)
                        .optional();
        return header.map(h -> h.toDomain(loadItems(h.id())));
    }

    @Override
    public Optional<DietPlan> findByIdForUpdate(UUID id) {
        Optional<PlanHeader> header =
                jdbc.sql("SELECT * FROM nutrition_diet_plan WHERE id = :id FOR UPDATE")
                        .param("id", id)
                        .query(JdbcDietPlanRepository::mapHeader)
                        .optional();
        return header.map(h -> h.toDomain(loadItems(h.id())));
    }

    @Override
    public int nextVersionNumber(UUID studentId) {
        Integer max =
                jdbc.sql(
                                "SELECT COALESCE(MAX(version_number), 0) FROM nutrition_diet_plan"
                                        + " WHERE student_id = :studentId")
                        .param("studentId", studentId)
                        .query(Integer.class)
                        .single();
        return (max != null ? max : 0) + 1;
    }

    @Override
    public List<DietPlan> findPublishedByStudent(UUID studentId) {
        List<PlanHeader> headers =
                jdbc.sql(
                                """
                                SELECT * FROM nutrition_diet_plan
                                WHERE student_id = :studentId AND status = 'PUBLISHED'
                                ORDER BY version_number DESC
                                """)
                        .param("studentId", studentId)
                        .query(JdbcDietPlanRepository::mapHeader)
                        .list();
        if (headers.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = headers.stream().map(PlanHeader::id).toList();
        Map<UUID, List<DietItem>> itemsByPlan =
                jdbc
                        .sql(
                                """
                                SELECT * FROM nutrition_diet_item
                                WHERE diet_plan_id IN (:planIds)
                                ORDER BY diet_plan_id, ordinal ASC
                                """)
                        .param("planIds", ids)
                        .query((rs, rowNum) ->
                                Map.entry(rs.getObject("diet_plan_id", UUID.class), mapItem(rs)))
                        .list()
                        .stream()
                        .collect(
                                Collectors.groupingBy(
                                        Map.Entry::getKey,
                                        Collectors.mapping(
                                                Map.Entry::getValue, Collectors.toList())));
        return headers.stream()
                .map(h -> h.toDomain(itemsByPlan.getOrDefault(h.id(), List.of())))
                .toList();
    }

    @Override
    public DietPlan insert(DietPlan plan) {
        jdbc.sql(
                        """
                        INSERT INTO nutrition_diet_plan (
                            id, student_id, nutritionist_id, professional_registry, title, notes,
                            source, version_number, status, valid_from, valid_to,
                            publish_idempotency_key, published_at, revoked_at,
                            created_at, updated_at, version
                        ) VALUES (
                            :id, :studentId, :nutritionistId, :registry, :title, :notes,
                            :source, :versionNumber, :status, :validFrom, :validTo,
                            :publishIdem, :publishedAt, :revokedAt,
                            :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", plan.id())
                .param("studentId", plan.studentId())
                .param("nutritionistId", plan.nutritionistId())
                .param("registry", plan.professionalRegistry())
                .param("title", plan.title())
                .param("notes", plan.notes())
                .param("source", plan.source().name())
                .param("versionNumber", plan.versionNumber())
                .param("status", plan.status().name())
                .param("validFrom", Date.valueOf(plan.validFrom()))
                .param("validTo", plan.validTo() != null ? Date.valueOf(plan.validTo()) : null)
                .param("publishIdem", plan.publishIdempotencyKey())
                .param(
                        "publishedAt",
                        plan.publishedAt() != null ? Timestamp.from(plan.publishedAt()) : null)
                .param(
                        "revokedAt",
                        plan.revokedAt() != null ? Timestamp.from(plan.revokedAt()) : null)
                .param("createdAt", Timestamp.from(plan.createdAt()))
                .param("updatedAt", Timestamp.from(plan.updatedAt()))
                .param("version", plan.version())
                .update();

        for (DietItem item : plan.items()) {
            jdbc.sql(
                            """
                            INSERT INTO nutrition_diet_item (
                                id, diet_plan_id, ordinal, meal_slot, food_name, amount, unit,
                                energy_kcal, protein_g, carbs_g, fat_g, notes
                            ) VALUES (
                                :id, :planId, :ordinal, :mealSlot, :foodName, :amount, :unit,
                                :energyKcal, :proteinG, :carbsG, :fatG, :notes
                            )
                            """)
                    .param("id", item.id())
                    .param("planId", plan.id())
                    .param("ordinal", item.ordinal())
                    .param("mealSlot", item.mealSlot().name())
                    .param("foodName", item.foodName())
                    .param("amount", item.amount())
                    .param("unit", item.unit().name())
                    .param("energyKcal", item.energyKcal())
                    .param("proteinG", item.proteinG())
                    .param("carbsG", item.carbsG())
                    .param("fatG", item.fatG())
                    .param("notes", item.notes())
                    .update();
        }
        return plan;
    }

    @Override
    public DietPlan update(DietPlan plan) {
        jdbc.sql(
                        """
                        UPDATE nutrition_diet_plan
                        SET status = :status,
                            publish_idempotency_key = :publishIdem,
                            published_at = :publishedAt,
                            revoked_at = :revokedAt,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("id", plan.id())
                .param("status", plan.status().name())
                .param("publishIdem", plan.publishIdempotencyKey())
                .param(
                        "publishedAt",
                        plan.publishedAt() != null ? Timestamp.from(plan.publishedAt()) : null)
                .param(
                        "revokedAt",
                        plan.revokedAt() != null ? Timestamp.from(plan.revokedAt()) : null)
                .param("updatedAt", Timestamp.from(plan.updatedAt()))
                .update();
        plan.setVersion(plan.version() + 1);
        return plan;
    }

    private List<DietItem> loadItems(UUID planId) {
        return jdbc.sql(
                        "SELECT * FROM nutrition_diet_item WHERE diet_plan_id = :planId ORDER BY"
                                + " ordinal ASC")
                .param("planId", planId)
                .query((rs, rowNum) -> mapItem(rs))
                .list();
    }

    private static DietItem mapItem(ResultSet rs) throws SQLException {
        return new DietItem(
                rs.getObject("id", UUID.class),
                rs.getInt("ordinal"),
                MealSlot.valueOf(rs.getString("meal_slot")),
                rs.getString("food_name"),
                rs.getBigDecimal("amount"),
                ServingUnit.valueOf(rs.getString("unit")),
                rs.getBigDecimal("energy_kcal"),
                rs.getBigDecimal("protein_g"),
                rs.getBigDecimal("carbs_g"),
                rs.getBigDecimal("fat_g"),
                rs.getString("notes"));
    }

    private static PlanHeader mapHeader(ResultSet rs, int rowNum) throws SQLException {
        Date validTo = rs.getDate("valid_to");
        Timestamp publishedAt = rs.getTimestamp("published_at");
        Timestamp revokedAt = rs.getTimestamp("revoked_at");
        return new PlanHeader(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("nutritionist_id", UUID.class),
                rs.getString("professional_registry"),
                rs.getString("title"),
                rs.getString("notes"),
                DietPlanSource.valueOf(rs.getString("source")),
                rs.getInt("version_number"),
                DietPlanStatus.valueOf(rs.getString("status")),
                rs.getDate("valid_from").toLocalDate(),
                validTo != null ? validTo.toLocalDate() : null,
                rs.getObject("publish_idempotency_key", UUID.class),
                publishedAt != null ? publishedAt.toInstant() : null,
                revokedAt != null ? revokedAt.toInstant() : null,
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private record PlanHeader(
            UUID id,
            UUID studentId,
            UUID nutritionistId,
            String professionalRegistry,
            String title,
            String notes,
            DietPlanSource source,
            int versionNumber,
            DietPlanStatus status,
            java.time.LocalDate validFrom,
            java.time.LocalDate validTo,
            UUID publishIdempotencyKey,
            java.time.Instant publishedAt,
            java.time.Instant revokedAt,
            java.time.Instant createdAt,
            java.time.Instant updatedAt,
            long version) {

        DietPlan toDomain(List<DietItem> items) {
            return new DietPlan(
                    id,
                    studentId,
                    nutritionistId,
                    professionalRegistry,
                    title,
                    notes,
                    source,
                    versionNumber,
                    status,
                    validFrom,
                    validTo,
                    publishIdempotencyKey,
                    publishedAt,
                    revokedAt,
                    createdAt,
                    updatedAt,
                    version,
                    items);
        }
    }
}
