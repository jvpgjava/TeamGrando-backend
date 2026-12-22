package io.github.jvpgjava.teamgrando.reward.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardRedemptionRepository;
import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductKind;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRewardRedemptionRepository implements RewardRedemptionRepository {

    private final JdbcClient jdbc;

    public JdbcRewardRedemptionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<RewardRedemption> findById(UUID id) {
        return jdbc.sql("SELECT * FROM reward_redemption WHERE id = :id")
                .param("id", id)
                .query(JdbcRewardRedemptionRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<RewardRedemption> findByIdForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM reward_redemption WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(JdbcRewardRedemptionRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<RewardRedemption> findByStudentAndIdempotencyKey(
            UUID studentId, UUID idempotencyKey) {
        return jdbc.sql(
                        """
                        SELECT * FROM reward_redemption
                        WHERE student_id = :studentId AND idempotency_key = :idemKey
                        """)
                .param("studentId", studentId)
                .param("idemKey", idempotencyKey)
                .query(JdbcRewardRedemptionRepository::mapRow)
                .optional();
    }

    @Override
    public long countActiveOrFulfilledQuantityForStudentProduct(UUID studentId, UUID productId) {
        Long sum =
                jdbc.sql(
                                """
                                SELECT COALESCE(SUM(quantity), 0)
                                FROM reward_redemption
                                WHERE student_id = :studentId
                                  AND product_id = :productId
                                  AND status IN ('RESERVED', 'APPROVED', 'FULFILLED')
                                """)
                        .param("studentId", studentId)
                        .param("productId", productId)
                        .query(Long.class)
                        .single();
        return sum != null ? sum : 0L;
    }

    @Override
    public List<RewardRedemption> findByStudentPage(
            UUID studentId, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
        if (cursorCreatedAt == null || cursorId == null) {
            return jdbc.sql(
                            """
                            SELECT * FROM reward_redemption
                            WHERE student_id = :studentId
                            ORDER BY created_at DESC, id DESC
                            LIMIT :limit
                            """)
                    .param("studentId", studentId)
                    .param("limit", limitPlusOne)
                    .query(JdbcRewardRedemptionRepository::mapRow)
                    .list();
        }
        return jdbc.sql(
                        """
                        SELECT * FROM reward_redemption
                        WHERE student_id = :studentId
                          AND (created_at, id) < (:cursorCreatedAt, :cursorId)
                        ORDER BY created_at DESC, id DESC
                        LIMIT :limit
                        """)
                .param("studentId", studentId)
                .param("cursorCreatedAt", Timestamp.from(cursorCreatedAt))
                .param("cursorId", cursorId)
                .param("limit", limitPlusOne)
                .query(JdbcRewardRedemptionRepository::mapRow)
                .list();
    }

    @Override
    public List<RewardRedemption> findAdminPage(
            RedemptionStatus status, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
        StringBuilder sql = new StringBuilder("SELECT * FROM reward_redemption WHERE 1 = 1");
        if (status != null) {
            sql.append(" AND status = :status");
        }
        if (cursorCreatedAt != null && cursorId != null) {
            sql.append(" AND (created_at, id) < (:cursorCreatedAt, :cursorId)");
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit");

        JdbcClient.StatementSpec spec = jdbc.sql(sql.toString()).param("limit", limitPlusOne);
        if (status != null) {
            spec = spec.param("status", status.name());
        }
        if (cursorCreatedAt != null && cursorId != null) {
            spec =
                    spec.param("cursorCreatedAt", Timestamp.from(cursorCreatedAt))
                            .param("cursorId", cursorId);
        }
        return spec.query(JdbcRewardRedemptionRepository::mapRow).list();
    }

    @Override
    public RewardRedemption insert(RewardRedemption redemption) {
        jdbc.sql(
                        """
                        INSERT INTO reward_redemption (
                            id, student_id, product_id,
                            product_code_snapshot, product_title_snapshot,
                            product_kind_snapshot, policy_version_snapshot,
                            quantity, unit_price_gc_snapshot, total_cost_gc_snapshot,
                            status, decision_reason, fulfillment_ref_masked, decided_by,
                            idempotency_key, last_transition_idem_key,
                            created_at, updated_at, decided_at, fulfilled_at, version
                        ) VALUES (
                            :id, :studentId, :productId,
                            :codeSnap, :titleSnap,
                            :kindSnap, :policySnap,
                            :quantity, :unitPriceSnap, :totalCostSnap,
                            :status, :decisionReason, :fulfillmentRefMasked, :decidedBy,
                            :idempotencyKey, :lastTransitionIdemKey,
                            :createdAt, :updatedAt, :decidedAt, :fulfilledAt, :version
                        )
                        """)
                .param("id", redemption.id())
                .param("studentId", redemption.studentId())
                .param("productId", redemption.productId())
                .param("codeSnap", redemption.productCodeSnapshot())
                .param("titleSnap", redemption.productTitleSnapshot())
                .param("kindSnap", redemption.productKindSnapshot().name())
                .param("policySnap", redemption.policyVersionSnapshot())
                .param("quantity", redemption.quantity())
                .param("unitPriceSnap", redemption.unitPriceGcSnapshot())
                .param("totalCostSnap", redemption.totalCostGcSnapshot())
                .param("status", redemption.status().name())
                .param("decisionReason", redemption.decisionReason())
                .param("fulfillmentRefMasked", redemption.fulfillmentRefMasked())
                .param("decidedBy", redemption.decidedBy())
                .param("idempotencyKey", redemption.idempotencyKey())
                .param("lastTransitionIdemKey", redemption.lastTransitionIdemKey())
                .param("createdAt", Timestamp.from(redemption.createdAt()))
                .param("updatedAt", Timestamp.from(redemption.updatedAt()))
                .param(
                        "decidedAt",
                        redemption.decidedAt() != null
                                ? Timestamp.from(redemption.decidedAt())
                                : null)
                .param(
                        "fulfilledAt",
                        redemption.fulfilledAt() != null
                                ? Timestamp.from(redemption.fulfilledAt())
                                : null)
                .param("version", redemption.version())
                .update();
        return redemption;
    }

    @Override
    public RewardRedemption update(RewardRedemption redemption) {
        jdbc.sql(
                        """
                        UPDATE reward_redemption
                        SET status = :status,
                            decision_reason = :decisionReason,
                            fulfillment_ref_masked = :fulfillmentRefMasked,
                            decided_by = :decidedBy,
                            last_transition_idem_key = :lastTransitionIdemKey,
                            updated_at = :updatedAt,
                            decided_at = :decidedAt,
                            fulfilled_at = :fulfilledAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("id", redemption.id())
                .param("status", redemption.status().name())
                .param("decisionReason", redemption.decisionReason())
                .param("fulfillmentRefMasked", redemption.fulfillmentRefMasked())
                .param("decidedBy", redemption.decidedBy())
                .param("lastTransitionIdemKey", redemption.lastTransitionIdemKey())
                .param("updatedAt", Timestamp.from(redemption.updatedAt()))
                .param(
                        "decidedAt",
                        redemption.decidedAt() != null
                                ? Timestamp.from(redemption.decidedAt())
                                : null)
                .param(
                        "fulfilledAt",
                        redemption.fulfilledAt() != null
                                ? Timestamp.from(redemption.fulfilledAt())
                                : null)
                .update();
        redemption.setVersion(redemption.version() + 1);
        return redemption;
    }

    private static RewardRedemption mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp decidedAt = rs.getTimestamp("decided_at");
        Timestamp fulfilledAt = rs.getTimestamp("fulfilled_at");
        return new RewardRedemption(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("product_id", UUID.class),
                rs.getString("product_code_snapshot"),
                rs.getString("product_title_snapshot"),
                RewardProductKind.valueOf(rs.getString("product_kind_snapshot")),
                rs.getString("policy_version_snapshot"),
                rs.getInt("quantity"),
                rs.getLong("unit_price_gc_snapshot"),
                rs.getLong("total_cost_gc_snapshot"),
                RedemptionStatus.valueOf(rs.getString("status")),
                rs.getString("decision_reason"),
                rs.getString("fulfillment_ref_masked"),
                rs.getObject("decided_by", UUID.class),
                rs.getObject("idempotency_key", UUID.class),
                rs.getObject("last_transition_idem_key", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                decidedAt != null ? decidedAt.toInstant() : null,
                fulfilledAt != null ? fulfilledAt.toInstant() : null,
                rs.getLong("version"));
    }
}
