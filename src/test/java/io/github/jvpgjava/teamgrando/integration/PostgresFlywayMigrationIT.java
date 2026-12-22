package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;

class PostgresFlywayMigrationIT {

    @Test
    void migratesEmptyNativePostgresWithMigratorRoleAndRestrictsAppRoleDdl() throws Exception {
        String url = PostgresTestSupport.requireEnv("TEST_DB_URL");
        PostgresTestSupport.validateNonProductionPostgresUrl(url);

        String appUser = PostgresTestSupport.requireEnv("TEST_DB_USER");
        String appPassword = PostgresTestSupport.requireEnv("TEST_DB_PASSWORD");
        String migratorUser = PostgresTestSupport.requireEnv("TEST_MIGRATION_DB_USER");
        String migratorPassword = PostgresTestSupport.requireEnv("TEST_MIGRATION_DB_PASSWORD");

        assertThat(appUser)
                .as("Application and migration roles must be distinct")
                .isNotEqualTo(migratorUser);

        Flyway flyway =
                Flyway.configure()
                        .dataSource(url, migratorUser, migratorPassword)
                        .locations("classpath:db/migration")
                        .cleanDisabled(false)
                        .load();

        flyway.clean();
        MigrateResult firstMigration = flyway.migrate();
        assertThat(firstMigration.migrationsExecuted).isEqualTo(12);
        assertThat(firstMigration.targetSchemaVersion).isEqualTo("12");

        MigrateResult secondMigration = flyway.migrate();
        assertThat(secondMigration.migrationsExecuted).isZero();
        flyway.validate();

        try (Connection migratorConn =
                DriverManager.getConnection(url, migratorUser, migratorPassword)) {
            DatabaseMetaData metaData = migratorConn.getMetaData();
            assertThat(metaData.getDatabaseProductName()).isEqualTo("PostgreSQL");

            List<String> publicTables = new ArrayList<>();
            try (PreparedStatement stmt =
                            migratorConn.prepareStatement(
                                    "SELECT tablename FROM pg_tables WHERE schemaname = 'public'"
                                            + " ORDER BY tablename");
                    ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    publicTables.add(rs.getString(1));
                }
            }
            assertThat(publicTables)
                    .containsExactly(
                            "audit_entry",
                            "flyway_schema_history",
                            "game_account",
                            "game_balance",
                            "game_ledger_entry",
                            "game_rule",
                            "habit_appeal",
                            "habit_checkin",
                            "habit_goal",
                            "habit_review",
                            "habit_template",
                            "health_goal",
                            "health_goal_reflection",
                            "health_measurement",
                            "identity_account",
                            "identity_audit_event",
                            "identity_coach_assignment",
                            "identity_consent",
                            "identity_invitation",
                            "identity_mfa_factor",
                            "identity_mfa_recovery_code",
                            "identity_password_reset_token",
                            "identity_privacy_request",
                            "identity_role_assignment",
                            "identity_session",
                            "infra_inbox",
                            "infra_outbox",
                            "media_asset",
                            "media_asset_grant",
                            "notification_item",
                            "notification_preference",
                            "nutrition_diet_item",
                            "nutrition_diet_plan",
                            "nutrition_food",
                            "nutrition_label_scan",
                            "nutrition_meal_log",
                            "progression_exercise_daily",
                            "progression_rebuild_job",
                            "reward_product",
                            "reward_redemption",
                            "reward_stock_movement",
                            "season_participation",
                            "season_period",
                            "season_rank_tier",
                            "season_score",
                            "season_score_event",
                            "season_snapshot",
                            "training_exercise",
                            "training_plan",
                            "training_plan_assignment",
                            "training_plan_day",
                            "training_plan_version",
                            "training_prescribed_exercise",
                            "training_workout_correction",
                            "training_workout_session",
                            "training_workout_set");
        }

        try (Connection appConn = DriverManager.getConnection(url, appUser, appPassword);
                Statement stmt = appConn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM identity_account")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isZero();
            }

            assertThatThrownBy(
                            () -> stmt.execute("CREATE TABLE unauthorized_app_ddl_probe (id INT)"))
                    .isInstanceOf(SQLException.class)
                    .satisfies(
                            ex -> assertThat(((SQLException) ex).getSQLState()).isEqualTo("42501"));
        }
    }
}
