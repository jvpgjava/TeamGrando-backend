package io.github.jvpgjava.teamgrando.nutrition.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.MealLogRepository;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSnapshot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSource;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMealLogRepository implements MealLogRepository {

    private final JdbcClient jdbc;

    public JdbcMealLogRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<MealLog> findActiveById(UUID id) {
        return jdbc.sql("SELECT * FROM nutrition_meal_log WHERE id = :id AND deleted_at IS NULL")
                .param("id", id)
                .query(JdbcMealLogRepository::mapRow)
                .optional();
    }

    @Override
    public List<MealLog> findActiveByStudentPage(
            UUID studentId,
            LocalDate fromDate,
            LocalDate toDate,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT * FROM nutrition_meal_log
                        WHERE student_id = :studentId AND deleted_at IS NULL
                        """);
        if (fromDate != null) {
            sql.append(" AND local_date >= :fromDate");
        }
        if (toDate != null) {
            sql.append(" AND local_date <= :toDate");
        }
        if (cursorCreatedAt != null && cursorId != null) {
            sql.append(
                    " AND (created_at < :cursorTs OR (created_at = :cursorTs AND id < :cursorId))");
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit");

        JdbcClient.StatementSpec spec =
                jdbc.sql(sql.toString()).param("studentId", studentId).param("limit", limitPlusOne);
        if (fromDate != null) {
            spec = spec.param("fromDate", Date.valueOf(fromDate));
        }
        if (toDate != null) {
            spec = spec.param("toDate", Date.valueOf(toDate));
        }
        if (cursorCreatedAt != null && cursorId != null) {
            spec =
                    spec.param("cursorTs", Timestamp.from(cursorCreatedAt))
                            .param("cursorId", cursorId);
        }
        return spec.query(JdbcMealLogRepository::mapRow).list();
    }

    @Override
    public List<MealLog> findActiveByStudentAndDate(UUID studentId, LocalDate date) {
        return jdbc.sql(
                        """
                        SELECT * FROM nutrition_meal_log
                        WHERE student_id = :studentId AND local_date = :localDate AND deleted_at IS NULL
                        ORDER BY created_at ASC, id ASC
                        """)
                .param("studentId", studentId)
                .param("localDate", Date.valueOf(date))
                .query(JdbcMealLogRepository::mapRow)
                .list();
    }

    @Override
    public MealLog insert(MealLog log) {
        FoodSnapshot snap = log.foodSnapshot();
        NutrientValues base = snap.baseNutrients();
        NutrientValues calc = log.calculatedNutrients();
        jdbc.sql(
                        """
                        INSERT INTO nutrition_meal_log (
                            id, student_id, local_date, timezone, meal_slot, food_id,
                            snapshot_food_name, snapshot_brand, snapshot_source,
                            snapshot_base_unit, snapshot_base_amount, snapshot_density_g_per_ml,
                            snapshot_energy_kcal, snapshot_protein_g, snapshot_carbs_g,
                            snapshot_fat_g, snapshot_fiber_g, snapshot_sodium_mg,
                            consumed_amount, consumed_unit,
                            calc_energy_kcal, calc_protein_g, calc_carbs_g,
                            calc_fat_g, calc_fiber_g, calc_sodium_mg,
                            note, voluntary_reflection, deleted_at, created_at, updated_at, version
                        ) VALUES (
                            :id, :studentId, :localDate, :timezone, :mealSlot, :foodId,
                            :snapName, :snapBrand, :snapSource,
                            :snapBaseUnit, :snapBaseAmount, :snapDensity,
                            :snapEnergy, :snapProtein, :snapCarbs,
                            :snapFat, :snapFiber, :snapSodium,
                            :consumedAmount, :consumedUnit,
                            :calcEnergy, :calcProtein, :calcCarbs,
                            :calcFat, :calcFiber, :calcSodium,
                            :note, :voluntaryReflection, :deletedAt, :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", log.id())
                .param("studentId", log.studentId())
                .param("localDate", Date.valueOf(log.localDate()))
                .param("timezone", log.timezone())
                .param("mealSlot", log.mealSlot().name())
                .param("foodId", log.foodId())
                .param("snapName", snap.name())
                .param("snapBrand", snap.brand())
                .param("snapSource", snap.source().name())
                .param("snapBaseUnit", snap.baseUnit().name())
                .param("snapBaseAmount", snap.baseAmount())
                .param("snapDensity", snap.densityGPerMl())
                .param("snapEnergy", base.energyKcal())
                .param("snapProtein", base.proteinG())
                .param("snapCarbs", base.carbsG())
                .param("snapFat", base.fatG())
                .param("snapFiber", base.fiberG())
                .param("snapSodium", base.sodiumMg())
                .param("consumedAmount", log.consumedAmount())
                .param("consumedUnit", log.consumedUnit().name())
                .param("calcEnergy", calc.energyKcal())
                .param("calcProtein", calc.proteinG())
                .param("calcCarbs", calc.carbsG())
                .param("calcFat", calc.fatG())
                .param("calcFiber", calc.fiberG())
                .param("calcSodium", calc.sodiumMg())
                .param("note", log.note())
                .param("voluntaryReflection", log.voluntaryReflection())
                .param(
                        "deletedAt",
                        log.deletedAt() != null ? Timestamp.from(log.deletedAt()) : null)
                .param("createdAt", Timestamp.from(log.createdAt()))
                .param("updatedAt", Timestamp.from(log.updatedAt()))
                .param("version", log.version())
                .update();
        return log;
    }

    @Override
    public MealLog updateCheckingVersion(MealLog log, long expectedVersion) {
        NutrientValues calc = log.calculatedNutrients();
        int updated =
                jdbc.sql(
                                """
                                UPDATE nutrition_meal_log
                                SET local_date = :localDate,
                                    meal_slot = :mealSlot,
                                    consumed_amount = :consumedAmount,
                                    consumed_unit = :consumedUnit,
                                    calc_energy_kcal = :calcEnergy,
                                    calc_protein_g = :calcProtein,
                                    calc_carbs_g = :calcCarbs,
                                    calc_fat_g = :calcFat,
                                    calc_fiber_g = :calcFiber,
                                    calc_sodium_mg = :calcSodium,
                                    note = :note,
                                    deleted_at = :deletedAt,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("id", log.id())
                        .param("expectedVersion", expectedVersion)
                        .param("localDate", Date.valueOf(log.localDate()))
                        .param("mealSlot", log.mealSlot().name())
                        .param("consumedAmount", log.consumedAmount())
                        .param("consumedUnit", log.consumedUnit().name())
                        .param("calcEnergy", calc.energyKcal())
                        .param("calcProtein", calc.proteinG())
                        .param("calcCarbs", calc.carbsG())
                        .param("calcFat", calc.fatG())
                        .param("calcFiber", calc.fiberG())
                        .param("calcSodium", calc.sodiumMg())
                        .param("note", log.note())
                        .param(
                                "deletedAt",
                                log.deletedAt() != null ? Timestamp.from(log.deletedAt()) : null)
                        .param("updatedAt", Timestamp.from(log.updatedAt()))
                        .update();
        if (updated == 0) {
            throw new NutritionException(
                    ErrorCode.STALE_VERSION,
                    "Versão do registro alimentar desatualizada. Recarregue antes de salvar.");
        }
        log.setVersion(expectedVersion + 1);
        return log;
    }

    private static MealLog mapRow(ResultSet rs, int rowNum) throws SQLException {
        NutrientValues base =
                new NutrientValues(
                        rs.getBigDecimal("snapshot_energy_kcal"),
                        rs.getBigDecimal("snapshot_protein_g"),
                        rs.getBigDecimal("snapshot_carbs_g"),
                        rs.getBigDecimal("snapshot_fat_g"),
                        rs.getBigDecimal("snapshot_fiber_g"),
                        rs.getBigDecimal("snapshot_sodium_mg"));
        FoodSnapshot snap =
                new FoodSnapshot(
                        rs.getString("snapshot_food_name"),
                        rs.getString("snapshot_brand"),
                        FoodSource.valueOf(rs.getString("snapshot_source")),
                        ServingUnit.valueOf(rs.getString("snapshot_base_unit")),
                        rs.getBigDecimal("snapshot_base_amount"),
                        rs.getBigDecimal("snapshot_density_g_per_ml"),
                        base);
        NutrientValues calc =
                new NutrientValues(
                        rs.getBigDecimal("calc_energy_kcal"),
                        rs.getBigDecimal("calc_protein_g"),
                        rs.getBigDecimal("calc_carbs_g"),
                        rs.getBigDecimal("calc_fat_g"),
                        rs.getBigDecimal("calc_fiber_g"),
                        rs.getBigDecimal("calc_sodium_mg"));
        Timestamp deletedAt = rs.getTimestamp("deleted_at");
        return new MealLog(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getDate("local_date").toLocalDate(),
                rs.getString("timezone"),
                MealSlot.valueOf(rs.getString("meal_slot")),
                rs.getObject("food_id", UUID.class),
                snap,
                rs.getBigDecimal("consumed_amount"),
                ServingUnit.valueOf(rs.getString("consumed_unit")),
                calc,
                rs.getString("note"),
                rs.getBoolean("voluntary_reflection"),
                deletedAt != null ? deletedAt.toInstant() : null,
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
