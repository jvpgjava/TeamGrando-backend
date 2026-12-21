package io.github.jvpgjava.teamgrando.nutrition.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanRepository;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScanStatus;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcLabelScanRepository implements LabelScanRepository {

    private final JdbcClient jdbc;

    public JdbcLabelScanRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<LabelScan> findById(UUID id) {
        return jdbc.sql("SELECT * FROM nutrition_label_scan WHERE id = :id")
                .param("id", id)
                .query(JdbcLabelScanRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<LabelScan> findByIdForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM nutrition_label_scan WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(JdbcLabelScanRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<LabelScan> findByStudentAndIdempotencyKey(UUID studentId, UUID idempotencyKey) {
        return jdbc.sql(
                        """
                        SELECT * FROM nutrition_label_scan
                        WHERE student_id = :studentId AND idempotency_key = :idemKey
                        """)
                .param("studentId", studentId)
                .param("idemKey", idempotencyKey)
                .query(JdbcLabelScanRepository::mapRow)
                .optional();
    }

    @Override
    public LabelScan insert(LabelScan scan) {
        NutrientValues n = scan.parsedNutrients();
        jdbc.sql(
                        """
                        INSERT INTO nutrition_label_scan (
                            id, student_id, asset_id, status, provider_name,
                            parsed_food_name, parsed_brand, parsed_base_unit, parsed_base_amount,
                            parsed_density_g_per_ml, parsed_energy_kcal, parsed_protein_g,
                            parsed_carbs_g, parsed_fat_g, parsed_fiber_g, parsed_sodium_mg,
                            confidence, confirmed_food_id, idempotency_key, confirm_idempotency_key,
                            created_at, confirmed_at, updated_at
                        ) VALUES (
                            :id, :studentId, :assetId, :status, :providerName,
                            :parsedFoodName, :parsedBrand, :parsedBaseUnit, :parsedBaseAmount,
                            :parsedDensity, :energyKcal, :proteinG,
                            :carbsG, :fatG, :fiberG, :sodiumMg,
                            :confidence, :confirmedFoodId, :idemKey, :confirmIdemKey,
                            :createdAt, :confirmedAt, :updatedAt
                        )
                        """)
                .param("id", scan.id())
                .param("studentId", scan.studentId())
                .param("assetId", scan.assetId())
                .param("status", scan.status().name())
                .param("providerName", scan.providerName())
                .param("parsedFoodName", scan.parsedFoodName())
                .param("parsedBrand", scan.parsedBrand())
                .param(
                        "parsedBaseUnit",
                        scan.parsedBaseUnit() != null ? scan.parsedBaseUnit().name() : null)
                .param("parsedBaseAmount", scan.parsedBaseAmount())
                .param("parsedDensity", scan.parsedDensityGPerMl())
                .param("energyKcal", n.energyKcal())
                .param("proteinG", n.proteinG())
                .param("carbsG", n.carbsG())
                .param("fatG", n.fatG())
                .param("fiberG", n.fiberG())
                .param("sodiumMg", n.sodiumMg())
                .param("confidence", scan.confidence())
                .param("confirmedFoodId", scan.confirmedFoodId())
                .param("idemKey", scan.idempotencyKey())
                .param("confirmIdemKey", scan.confirmIdempotencyKey())
                .param("createdAt", Timestamp.from(scan.createdAt()))
                .param(
                        "confirmedAt",
                        scan.confirmedAt() != null ? Timestamp.from(scan.confirmedAt()) : null)
                .param("updatedAt", Timestamp.from(scan.updatedAt()))
                .update();
        return scan;
    }

    @Override
    public LabelScan update(LabelScan scan) {
        jdbc.sql(
                        """
                        UPDATE nutrition_label_scan
                        SET status = :status,
                            confirmed_food_id = :confirmedFoodId,
                            confirm_idempotency_key = :confirmIdemKey,
                            confirmed_at = :confirmedAt,
                            updated_at = :updatedAt
                        WHERE id = :id
                        """)
                .param("id", scan.id())
                .param("status", scan.status().name())
                .param("confirmedFoodId", scan.confirmedFoodId())
                .param("confirmIdemKey", scan.confirmIdempotencyKey())
                .param(
                        "confirmedAt",
                        scan.confirmedAt() != null ? Timestamp.from(scan.confirmedAt()) : null)
                .param("updatedAt", Timestamp.from(scan.updatedAt()))
                .update();
        return scan;
    }

    private static LabelScan mapRow(ResultSet rs, int rowNum) throws SQLException {
        String rawUnit = rs.getString("parsed_base_unit");
        Timestamp confirmedAt = rs.getTimestamp("confirmed_at");
        NutrientValues parsed =
                new NutrientValues(
                        rs.getBigDecimal("parsed_energy_kcal"),
                        rs.getBigDecimal("parsed_protein_g"),
                        rs.getBigDecimal("parsed_carbs_g"),
                        rs.getBigDecimal("parsed_fat_g"),
                        rs.getBigDecimal("parsed_fiber_g"),
                        rs.getBigDecimal("parsed_sodium_mg"));
        return new LabelScan(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("asset_id", UUID.class),
                LabelScanStatus.valueOf(rs.getString("status")),
                rs.getString("provider_name"),
                rs.getString("parsed_food_name"),
                rs.getString("parsed_brand"),
                rawUnit != null ? ServingUnit.valueOf(rawUnit) : null,
                rs.getBigDecimal("parsed_base_amount"),
                rs.getBigDecimal("parsed_density_g_per_ml"),
                parsed,
                rs.getBigDecimal("confidence"),
                rs.getObject("confirmed_food_id", UUID.class),
                rs.getObject("idempotency_key", UUID.class),
                rs.getObject("confirm_idempotency_key", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                confirmedAt != null ? confirmedAt.toInstant() : null,
                rs.getTimestamp("updated_at").toInstant());
    }
}
