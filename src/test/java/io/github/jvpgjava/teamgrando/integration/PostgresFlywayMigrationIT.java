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
        assertThat(firstMigration.migrationsExecuted).isEqualTo(1);
        assertThat(firstMigration.targetSchemaVersion).isEqualTo("1");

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
            assertThat(publicTables).containsExactly("flyway_schema_history");
        }

        try (Connection appConn = DriverManager.getConnection(url, appUser, appPassword);
                Statement stmt = appConn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("SELECT 1")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }

            assertThatThrownBy(
                            () -> stmt.execute("CREATE TABLE unauthorized_app_ddl_probe (id INT)"))
                    .isInstanceOf(SQLException.class)
                    .satisfies(
                            ex -> assertThat(((SQLException) ex).getSQLState()).isEqualTo("42501"));
        }
    }
}
