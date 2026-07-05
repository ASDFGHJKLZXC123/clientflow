package com.clientflow.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Authoritative check that every committed {@code V*__*.sql} migration applies
 * cleanly against a real PostgreSQL instance (Testcontainers) — not H2.
 *
 * <p>The fast H2 unit/MockMvc suite disables Flyway and builds the schema from
 * JPA entities, so it never exercises the migration SQL (composite FKs,
 * {@code pgcrypto}, JSONB, etc.). This test closes that gap by running Flyway's
 * real {@code migrate()} + {@code validate()} against Postgres and asserting the
 * number of migrations applied equals the number of migration files on the
 * classpath (computed, never hardcoded, so V8/V9/... need no test edit).
 *
 * <p>Skips cleanly when Docker is unavailable, matching
 * {@code PostgresIntegrationTest}; the Docker-enabled CI runner executes it.
 */
@Testcontainers(disabledWithoutDocker = true)
class FlywayMigrationValidationTest {

    /** Matches Flyway versioned migrations: V<version>__<description>.sql */
    private static final Pattern VERSIONED_MIGRATION =
            Pattern.compile("^V\\d+(?:[._]\\d+)*__.+\\.sql$");

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("clientflow_migration_it")
                    .withUsername("cf_migrate")
                    .withPassword("cf_migrate");

    @Test
    void allCommittedMigrationsApplyAndValidateOnPostgres() throws IOException {
        int expectedMigrations = countMigrationFilesOnClasspath();
        assertThat(expectedMigrations)
                .as("at least one V*__*.sql migration must be present on the classpath")
                .isGreaterThan(0);

        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load();

        MigrateResult result = flyway.migrate();

        assertThat(result.success)
                .as("Flyway migrate() must succeed against real Postgres")
                .isTrue();
        assertThat(result.migrationsExecuted)
                .as("every committed V*__*.sql migration must be applied exactly once")
                .isEqualTo(expectedMigrations);

        // A follow-up validate() confirms checksums/order are internally consistent.
        assertThatCode(flyway::validate)
                .as("Flyway validate() must pass after a clean migrate()")
                .doesNotThrowAnyException();
    }

    /**
     * Counts the versioned migration files under {@code classpath:db/migration}
     * so the assertion tracks reality automatically as migrations are added.
     */
    private int countMigrationFilesOnClasspath() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:db/migration/*.sql");
        int count = 0;
        for (Resource resource : resources) {
            String filename = resource.getFilename();
            if (filename != null && VERSIONED_MIGRATION.matcher(filename).matches()) {
                count++;
            }
        }
        return count;
    }
}
