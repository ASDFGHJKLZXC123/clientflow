# ClientFlow Backend

Spring Boot backend workspace for authentication, organizations, users, tickets, comments, attachments, reports, notifications, and dashboard APIs.

## Stack

- **Java 21**
- **Maven** (Spring Boot 3.3.5 parent)
- **PostgreSQL** as the primary datastore
- **Flyway** for schema migrations

## Prerequisites

This project targets **Java 21** (`<java.version>21</java.version>` in `pom.xml`).
Building or testing with an older JDK (e.g. JDK 17) fails to compile. Make sure
`java -version` and Maven's JDK both report 21. A `.java-version` file is
included for tooling (jenv / asdf) that honors it; otherwise set `JAVA_HOME` to
a JDK 21 install before running `mvn`. The Java target is intentionally 21 and
must not be lowered.

## Local environment variables

The datasource is configured from the following variables (defaults shown). A
PostgreSQL instance must be reachable with these values before the app starts.

| Variable            | Default                   | Description           |
| ------------------- | ------------------------- | --------------------- |
| `POSTGRES_HOST`     | `localhost`               | Database host         |
| `POSTGRES_PORT`     | `5432`                    | Database port         |
| `POSTGRES_DB`       | `clientflow`              | Database name         |
| `POSTGRES_USER`     | `clientflow`              | Database username     |
| `POSTGRES_PASSWORD` | `clientflow_dev_password` | Database password     |

## Database

A running PostgreSQL database is required. On startup Flyway applies the
migrations under `src/main/resources/db/migration`, and JPA validates the schema
(`ddl-auto: validate`) against the migrated tables.

### pgcrypto extension

The foundation migration runs `CREATE EXTENSION IF NOT EXISTS pgcrypto` to
provide `gen_random_uuid()` for primary keys. This requires:

- The `pgcrypto` extension to be **available** on the server. It ships with the
  official `postgres` Docker image (and most distributions' `postgresql-contrib`
  package), so the bundled `docker-compose.yml` works out of the box.
- The migration database user to have **privilege to create the extension**
  (superuser, or a role granted `CREATE` on the database / `rds_superuser` on
  AWS RDS). The default `clientflow` superuser created by the Docker image
  satisfies this.

On managed Postgres where the application user cannot create extensions, have an
administrator pre-install it once: `CREATE EXTENSION IF NOT EXISTS pgcrypto;`.

## Run

```bash
mvn spring-boot:run
```

## Test

```bash
mvn test
```

The test suite includes 126 tests. Three tests live in `PostgresIntegrationTest`
and are annotated with `@Testcontainers(disabledWithoutDocker = true)`. When
Docker is not reachable (e.g. GitHub Actions without Docker socket, or a bare dev
machine without the daemon running) those three tests are silently skipped and
the remaining 123 tests run normally. When Docker is available, the Testcontainers
class spins up a real Postgres container, applies Flyway migrations, and asserts
seeded-data correctness — validating the full schema and migration chain against
actual Postgres rather than the H2 in-memory database used by the rest of the
suite.

## Endpoints

- `GET /api/health` — application health check (`{"status":"UP","service":"clientflow-backend"}`)
- `GET /actuator/health` — Spring Boot Actuator health endpoint

## API docs (Swagger / OpenAPI)

Locally the OpenAPI spec (`/v3/api-docs`) and Swagger UI (`/swagger-ui.html`)
are reachable **without authentication** for Capstone convenience. This is
controlled by `clientflow.security.public-api-docs` (default `true`).

For production, run with the `prod` profile
(`--spring.profiles.active=prod`). `application-prod.yml` sets
`clientflow.security.public-api-docs: false` (so the docs paths require
authentication) and disables springdoc entirely, keeping the API surface
unexposed.
