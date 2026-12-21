package io.github.jvpgjava.teamgrando.nutrition.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionFoodRepository;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSnapshot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSource;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutritionFood;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcNutritionFoodRepository implements NutritionFoodRepository {

    private final JdbcClient jdbc;

    public JdbcNutritionFoodRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<NutritionFood> findById(UUID id) {
        return jdbc.sql("SELECT * FROM nutrition_food WHERE id = :id")
                .param("id", id)
                .query(JdbcNutritionFoodRepository::mapRow)
                .optional();
    }

    @Override
    public List<NutritionFood> searchPage(
            UUID requesterId, String query, String cursorName, UUID cursorId, int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT * FROM nutrition_food
                        WHERE (created_by IS NULL OR created_by = :requesterId)
                        """);
        if (query != null && !query.isBlank()) {
            sql.append(" AND (LOWER(name) LIKE :q OR LOWER(COALESCE(brand, '')) LIKE :q)");
        }
        if (cursorName != null && cursorId != null) {
            sql.append(
                    " AND (LOWER(name) > LOWER(:cursorName) OR (LOWER(name) = LOWER(:cursorName)"
                            + " AND id > :cursorId))");
        }
        sql.append(" ORDER BY LOWER(name) ASC, id ASC LIMIT :limit");

        JdbcClient.StatementSpec spec =
                jdbc.sql(sql.toString())
                        .param("requesterId", requesterId)
                        .param("limit", limitPlusOne);
        if (query != null && !query.isBlank()) {
            spec = spec.param("q", "%" + query.toLowerCase() + "%");
        }
        if (cursorName != null && cursorId != null) {
            spec = spec.param("cursorName", cursorName).param("cursorId", cursorId);
        }
        return spec.query(JdbcNutritionFoodRepository::mapRow).list();
    }

    @Override
    public NutritionFood insert(NutritionFood food) {
        NutrientValues n = food.baseNutrients();
        jdbc.sql(
                        """
                        INSERT INTO nutrition_food (
                            id, code, name, brand, source, base_unit, base_amount, density_g_per_ml,
                            energy_kcal, protein_g, carbs_g, fat_g, fiber_g, sodium_mg,
                            created_by, created_at, updated_at
                        ) VALUES (
                            :id, :code, :name, :brand, :source, :baseUnit, :baseAmount, :density,
                            :energyKcal, :proteinG, :carbsG, :fatG, :fiberG, :sodiumMg,
                            :createdBy, :createdAt, :updatedAt
                        )
                        """)
                .param("id", food.id())
                .param("code", food.code())
                .param("name", food.name())
                .param("brand", food.brand())
                .param("source", food.source().name())
                .param("baseUnit", food.baseUnit().name())
                .param("baseAmount", food.baseAmount())
                .param("density", food.densityGPerMl())
                .param("energyKcal", n.energyKcal())
                .param("proteinG", n.proteinG())
                .param("carbsG", n.carbsG())
                .param("fatG", n.fatG())
                .param("fiberG", n.fiberG())
                .param("sodiumMg", n.sodiumMg())
                .param("createdBy", food.createdBy())
                .param("createdAt", Timestamp.from(food.createdAt()))
                .param("updatedAt", Timestamp.from(food.updatedAt()))
                .update();
        return food;
    }

    private static NutritionFood mapRow(ResultSet rs, int rowNum) throws SQLException {
        NutrientValues nutrients =
                new NutrientValues(
                        rs.getBigDecimal("energy_kcal"),
                        rs.getBigDecimal("protein_g"),
                        rs.getBigDecimal("carbs_g"),
                        rs.getBigDecimal("fat_g"),
                        rs.getBigDecimal("fiber_g"),
                        rs.getBigDecimal("sodium_mg"));
        FoodSnapshot snapshot =
                new FoodSnapshot(
                        rs.getString("name"),
                        rs.getString("brand"),
                        FoodSource.valueOf(rs.getString("source")),
                        ServingUnit.valueOf(rs.getString("base_unit")),
                        rs.getBigDecimal("base_amount"),
                        rs.getBigDecimal("density_g_per_ml"),
                        nutrients);
        return new NutritionFood(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                snapshot,
                rs.getObject("created_by", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
