package io.github.jvpgjava.teamgrando.reward.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardProductRepository;
import io.github.jvpgjava.teamgrando.reward.domain.exception.RewardException;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductKind;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductStatus;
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
public class JdbcRewardProductRepository implements RewardProductRepository {

    private final JdbcClient jdbc;

    public JdbcRewardProductRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<RewardProduct> findAll() {
        return jdbc.sql("SELECT * FROM reward_product ORDER BY created_at DESC, id DESC")
                .query(JdbcRewardProductRepository::mapRow)
                .list();
    }

    @Override
    public List<RewardProduct> findActiveAt(Instant now) {
        return jdbc.sql(
                        """
                        SELECT * FROM reward_product
                        WHERE status = 'ACTIVE'
                          AND (valid_from IS NULL OR valid_from <= :now)
                          AND (valid_to IS NULL OR valid_to >= :now)
                        ORDER BY price_gc ASC, created_at DESC, id DESC
                        """)
                .param("now", Timestamp.from(now))
                .query(JdbcRewardProductRepository::mapRow)
                .list();
    }

    @Override
    public Optional<RewardProduct> findById(UUID id) {
        return jdbc.sql("SELECT * FROM reward_product WHERE id = :id")
                .param("id", id)
                .query(JdbcRewardProductRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<RewardProduct> findByIdForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM reward_product WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(JdbcRewardProductRepository::mapRow)
                .optional();
    }

    @Override
    public boolean existsByCode(String code) {
        Long cnt =
                jdbc.sql("SELECT COUNT(*) FROM reward_product WHERE code = :code")
                        .param("code", code)
                        .query(Long.class)
                        .single();
        return cnt != null && cnt > 0;
    }

    @Override
    public RewardProduct insert(RewardProduct product) {
        jdbc.sql(
                        """
                        INSERT INTO reward_product (
                            id, code, title, description, kind, price_gc,
                            stock_available, stock_reserved, per_student_limit,
                            policy_version, status, valid_from, valid_to,
                            created_by, created_at, updated_at, version
                        ) VALUES (
                            :id, :code, :title, :description, :kind, :priceGc,
                            :stockAvailable, :stockReserved, :perStudentLimit,
                            :policyVersion, :status, :validFrom, :validTo,
                            :createdBy, :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", product.id())
                .param("code", product.code())
                .param("title", product.title())
                .param("description", product.description())
                .param("kind", product.kind().name())
                .param("priceGc", product.priceGc())
                .param("stockAvailable", product.stockAvailable())
                .param("stockReserved", product.stockReserved())
                .param("perStudentLimit", product.perStudentLimit())
                .param("policyVersion", product.policyVersion())
                .param("status", product.status().name())
                .param(
                        "validFrom",
                        product.validFrom() != null ? Timestamp.from(product.validFrom()) : null)
                .param(
                        "validTo",
                        product.validTo() != null ? Timestamp.from(product.validTo()) : null)
                .param("createdBy", product.createdBy())
                .param("createdAt", Timestamp.from(product.createdAt()))
                .param("updatedAt", Timestamp.from(product.updatedAt()))
                .param("version", product.version())
                .update();
        return product;
    }

    @Override
    public RewardProduct updateCheckingVersion(RewardProduct product, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE reward_product
                                SET title = :title,
                                    description = :description,
                                    price_gc = :priceGc,
                                    stock_available = :stockAvailable,
                                    stock_reserved = :stockReserved,
                                    per_student_limit = :perStudentLimit,
                                    policy_version = :policyVersion,
                                    status = :status,
                                    valid_from = :validFrom,
                                    valid_to = :validTo,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("id", product.id())
                        .param("expectedVersion", expectedVersion)
                        .param("title", product.title())
                        .param("description", product.description())
                        .param("priceGc", product.priceGc())
                        .param("stockAvailable", product.stockAvailable())
                        .param("stockReserved", product.stockReserved())
                        .param("perStudentLimit", product.perStudentLimit())
                        .param("policyVersion", product.policyVersion())
                        .param("status", product.status().name())
                        .param(
                                "validFrom",
                                product.validFrom() != null
                                        ? Timestamp.from(product.validFrom())
                                        : null)
                        .param(
                                "validTo",
                                product.validTo() != null
                                        ? Timestamp.from(product.validTo())
                                        : null)
                        .param("updatedAt", Timestamp.from(product.updatedAt()))
                        .update();
        if (updated == 0) {
            throw new RewardException(
                    ErrorCode.STALE_VERSION,
                    "Versão do produto desatualizada. Recarregue antes de salvar.");
        }
        product.setVersion(expectedVersion + 1);
        return product;
    }

    @Override
    public RewardProduct updateLocked(RewardProduct product) {
        jdbc.sql(
                        """
                        UPDATE reward_product
                        SET stock_available = :stockAvailable,
                            stock_reserved = :stockReserved,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("id", product.id())
                .param("stockAvailable", product.stockAvailable())
                .param("stockReserved", product.stockReserved())
                .param("updatedAt", Timestamp.from(product.updatedAt()))
                .update();
        product.setVersion(product.version() + 1);
        return product;
    }

    private static RewardProduct mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp validFrom = rs.getTimestamp("valid_from");
        Timestamp validTo = rs.getTimestamp("valid_to");
        return new RewardProduct(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("title"),
                rs.getString("description"),
                RewardProductKind.valueOf(rs.getString("kind")),
                rs.getLong("price_gc"),
                rs.getInt("stock_available"),
                rs.getInt("stock_reserved"),
                rs.getObject("per_student_limit", Integer.class),
                rs.getString("policy_version"),
                RewardProductStatus.valueOf(rs.getString("status")),
                validFrom != null ? validFrom.toInstant() : null,
                validTo != null ? validTo.toInstant() : null,
                rs.getObject("created_by", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
