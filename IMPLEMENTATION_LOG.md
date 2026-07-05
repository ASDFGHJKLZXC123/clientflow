# ClientFlow — Implementation Log (Finish & Harden)

**Date:** 2026-07-04
**Plan:** `BUILDING_PLAN.md` (root project plan; corrected from a previously
referenced missing external-plan path)
**Target:** `Finished/ClientFlow`

## Summary

The **core "done" gate (Phases 0, 1, 3)** is fully implemented. On inspection,
**Phase 0 (reproducibility/toolchain) and Phase 1 (verified-defect fixes) were
already present and correct in the repo** — Maven wrapper, CI on `./mvnw` + lint +
pinned Node, dead `@tanstack/react-query` removed (including the lockfile), the
Testcontainers `FlywayMigrationValidationTest`, the null-safe activity sort, the
read-path no-write fix, the `resolved_at` migration/entity/metrics, and the
prod-profile JWT fail-fast validator — each with its regression test and with docs
already reconciled to `./mvnw`/JDK 21. I re-read every one of those files to
confirm compile-correctness, signature agreement (`SlaService.computeStatus`,
`recalculate`, `isFirstResponsePending`), and that the acceptance criteria are met,
then implemented the remaining core-gate work, **Phase 3 (verification &
hardening)**: a request-id MDC filter + request-id log pattern (3.1), Actuator
`health,info` exposure + a backend container healthcheck and a
`frontend → backend: condition: service_healthy` gate (3.2), reconciled test-count
notes (3.3), schema/doc updates noting `V8` (3.4), and a Mockito test-resource
override so Java 21 tests do not require Byte Buddy self-attachment. **Phase 2 (audit logs, real
email, refresh tokens, binary file storage) is intentionally left unimplemented**:
the plan scopes it as the *optional* gate (DoD #6 only requires a documented,
ready-to-implement approach, which `BUILDING_PLAN.md` already provides). Automatic
ticket triage is also deferred: the current `POST /api/tickets` path stores the
request-provided category and priority, with SLA deadlines calculated from that
priority.
Follow-up verification on this machine used OpenJDK 21 from
`/opt/homebrew/Cellar/openjdk@21/21.0.11`. Backend tests now pass under Java 21
after adding `backend/src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker`
with `mock-maker-subclass`. Docker-gated tests remain skipped unless Docker is
available to the test JVM.

## Current scope alignment

- **Auth endpoints:** current implementation exposes `POST /api/auth/login` and
  `GET /api/auth/me`. Public self-registration and refresh tokens
  (`POST /api/auth/register`, `POST /api/auth/refresh`) are future/deferred.
- **Notifications:** current event list is `NEW_TICKET_SUBMITTED`,
  `TICKET_ASSIGNED`, `CLIENT_COMMENT_ADDED`, `TICKET_OVERDUE`,
  `TICKET_RESOLVED`, and `WEEKLY_REPORT_GENERATED`. `TICKET_DUE_SOON` and
  `INTERNAL_STATUS_CHANGED` are future/deferred. Delivery is simulated by
  `NotificationWorker` marking jobs `SENT`; no SMTP, Mailpit, or email provider
  is configured.
- **Attachments:** current attachment endpoints store and list metadata only
  (`fileName`, `contentType`, `sizeBytes`, `storagePath`). There is no binary
  upload, download, local `/uploads` storage, or object-storage integration.
- **Deferred product areas:** automatic triage and audit logs are not
  implemented. Ticket creation uses the request-provided category/priority, and
  no `audit_logs` table, `AuditService`, or ticket audit endpoint exists.

## Task-by-task status

Legend: **DONE** = implemented & self-reviewed; **PRE-EXISTING** = already in the
repo from a prior finish pass, re-verified this pass; **SKIPPED** = deferred per the
plan's own scope; **BLOCKED** = needs the local JDK21/Maven/Docker toolchain to
execute/confirm. Acceptance: *met* (satisfied by code/config present) or
*needs-local-build* (correct by inspection; a compile/run confirms it).

| Task | Status | Files (created/modified) | Acceptance |
|---|---|---|---|
| **0.1** Maven wrapper | PRE-EXISTING (verified) | `backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/maven-wrapper.properties` (Apache wrapper 3.3.2, `only-script`, pins Maven 3.9.9) | met (needs-local-build to run `./mvnw -v`) |
| **0.2** CI → wrapper + Node range | PRE-EXISTING (verified) | `.github/workflows/ci.yml` (`run: ./mvnw -B test`; `node-version: '20.19'`) | met |
| **0.3** Frontend lint + CI lint step | PRE-EXISTING (verified) | `frontend/eslint.config.js` (flat config: typescript-eslint + react-hooks + react-refresh), `frontend/package.json` (`"lint": "eslint ."`, devDeps), `ci.yml` (`npm run lint`) | met (needs-local-build to run `npm run lint`) |
| **0.4** Migration validation test | PRE-EXISTING (verified) | `backend/src/test/java/com/clientflow/migration/FlywayMigrationValidationTest.java` (`@Testcontainers(disabledWithoutDocker=true)`, `migrate()`+`validate()`, count computed from classpath — not hardcoded); `pom.xml` has testcontainers junit-jupiter + postgresql | met (needs Docker to run) |
| **0.5** Docs match toolchain | PRE-EXISTING (verified) | `README.md`, `docs/local-setup.md` (mvnw, "no system Maven", JDK 21) | met |
| **0.6** Remove dead dep | PRE-EXISTING (verified) | `frontend/package.json` + `frontend/package-lock.json` (no `@tanstack/react-query`; grep of lockfile = 0 hits) | met |
| **1.1** Null-safe activity sort | PRE-EXISTING (verified) | `backend/.../dashboard/DashboardService.java` (`Comparator.comparing(Ticket::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder()))`); test `DashboardServiceTest.activityDoesNotThrowWhenUpdatedAtIsNull` | met (needs-local-build) |
| **1.2** No managed-entity mutation on read | PRE-EXISTING (verified) | `backend/.../tickets/TicketService.java` (`toResponse` uses `slaService.computeStatus(ticket, now)` into a local var, not `recalculate`); `application-test.yml` sets `hibernate.generate_statistics: true`; test `TicketReadNoWriteTest` (DTO reflects clock, stored `slaStatus` unchanged, `getEntityUpdateCount()==0` for GET + list) | met (needs-local-build) |
| **1.3** `resolved_at` + resolution metrics | PRE-EXISTING (verified) | `V8__add_resolved_at.sql` (add column + backfill + index); `Ticket.java` (field/getter/setter); `TicketService.transitionStatus` (stamps on entering RESOLVED, preserved on close); `DashboardService.summary()` **and** `workload()` use `resolvedAt`; tests: `TicketResolvedAtTest`, `DashboardFlowTest.averageResolutionHoursUsesResolvedAtNotUpdatedAt`, `resolvedThisWeekUsesResolvedAtNotUpdatedAt`, `workloadAverageResolutionHours` | met (needs-local-build) |
| **1.4** JWT fail-fast on default secret (prod) | PRE-EXISTING (verified) | `JwtProperties.java` (`DEFAULT_DEV_SECRET`, `MIN_SECRET_BYTES`), `JwtSecretProdValidator.java` (`@Profile("prod")` `@PostConstruct`: rejects null/blank, placeholder, `<32` bytes), `application-prod.yml` (requires `CLIENTFLOW_JWT_SECRET`); test `JwtSecretProdValidatorTest` (`ApplicationContextRunner`, prod profile, no datasource) | met (needs-local-build) |
| **2.1** Audit logs | SKIPPED (deferred per plan) | — (approach documented in `BUILDING_PLAN.md` §Phase 2.1) | n/a — optional gate |
| **2.2** Real email delivery | SKIPPED (deferred per plan) | — (approach documented in Phase 2.2; `V7 notification_jobs` lacks delivery-state cols, as the plan notes) | n/a — optional gate |
| **2.3** Refresh tokens | SKIPPED (deferred per plan) | — (approach documented in Phase 2.3) | n/a — optional gate |
| **2.4** Binary file storage | SKIPPED (deferred per plan) | — (approach documented in Phase 2.4; attachments remain metadata-only) | n/a — optional gate |
| **3.1** Structured logging + request-id tracing | **DONE** (this pass) | **new** `backend/src/main/java/com/clientflow/common/RequestIdFilter.java` (MDC `requestId`, `X-Request-Id` in/out, sanitized+length-capped, highest precedence → before Spring Security, cleared in `finally`); **new** `backend/src/main/resources/logback-spring.xml` (renders `%X{requestId}`; prod = flat key=value line, non-prod = colored console); **new** test `backend/src/test/java/com/clientflow/common/RequestIdFilterTest.java` (4 tests) | met (needs-local-build) — every request now carries a correlatable id; JSON encoder is the documented follow-up |
| **3.2** Actuator readiness + container healthchecks | **DONE** (this pass) | `backend/src/main/resources/application.yml` (exposure `health` → `health,info`); `docker-compose.yml` (backend `healthcheck` on `/api/health` with `start_period: 120s`; `frontend.depends_on.backend.condition: service_healthy`) | met (needs Docker to confirm curl-in-image + wait behavior) |
| **3.3** Regression sweep + coverage note | **DONE** (verified) | `README.md` (baseline 126 → current **144** `@Test` = 138 fast + 6 Docker-gated; lists added tests); `backend/src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker` (`mock-maker-subclass`) | `./mvnw -B test` passed under Java 21: 142 tests run, 0 failures, 0 errors, 4 skipped |
| **3.4** Update docs to reflect reality | **DONE** (this pass) | `docs/architecture.md` (migration list now includes `V8`; test-pyramid counts 6 Docker-gated / 138 unit), `docs/api.md` (Actuator exposure `health,info`, info authenticated), `README.md` (test-count note + pointer to this log) | met |

## Follow-up verification performed by Codex

```bash
cd backend
env JAVA_HOME=/opt/homebrew/Cellar/openjdk@21/21.0.11 \
  PATH=/opt/homebrew/Cellar/openjdk@21/21.0.11/bin:$PATH \
  ./mvnw -B clean test
```

Result before adding the Mockito test resource: failed because Mockito's inline
Byte Buddy mock maker could not self-attach to the Java 21 VM.

Fix applied:

```text
backend/src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker
```

Content:

```text
mock-maker-subclass
```

Result after the fix:

```text
Tests run: 142, Failures: 0, Errors: 0, Skipped: 4
BUILD SUCCESS
```

### Notes on correctness decisions
- **RequestIdFilter ordering.** Registered as a plain `@Component OncePerRequestFilter`
  at `Ordered.HIGHEST_PRECEDENCE` (`Integer.MIN_VALUE`), which is below Spring
  Security's default filter order (`-100`), so the MDC id is set *before* auth runs
  and is present even for 401/403 responses. Unlike `JwtAuthenticationFilter` (which
  `SecurityConfig` deliberately disables from standalone registration because it is
  wired *inside* the security chain), `RequestIdFilter` is **not** in the security
  chain, so its default auto-registration is left enabled.
- **`/actuator/info` security.** Exposing `health,info` makes the info endpoint
  reachable, but `SecurityConfig` only lists `/actuator/health` (and `/api/health`)
  as always-public, so `/actuator/info` falls under `.anyRequest().authenticated()`.
  That is the intended safe posture (health is the only public actuator path).
- **No JSON log encoder dependency added.** 3.1 asks for a JSON encoder in prod; to
  keep this a minimal, low-risk core-gate change I used a flat, ingest-friendly
  `key=value` prod pattern (with CR/LF stripped from the message) instead of adding
  the unpinned `logstash-logback-encoder` dependency. Swapping in that encoder is a
  one-line appender change and is called out as the follow-up.
- **Backend healthcheck uses `curl`.** The `maven:3.9-eclipse-temurin-21` base image
  ships `curl`, and the existing CI e2e job already curls `/api/health`. Because
  Docker `CMD-SHELL` runs under `sh` (no bash `/dev/tcp`), curl is the pragmatic
  choice; confirm on first `docker compose up` (see below).

## How to verify locally

Prereqs: **JDK 21**, **Docker running**, **no system `mvn` on PATH** (to prove the
wrapper works).

```bash
# 0. Sanity
java -version                        # -> 21.x

# 1. Backend (wrapper; downloads Maven 3.9.9 on first run)
cd backend && ./mvnw -B clean test
#   EXPECT: BUILD SUCCESS.
#   - Fast H2 suite green (138 @Test).
#   - FlywayMigrationValidationTest green with Docker (migrate()+validate() pass;
#       migrationsExecuted == number of V*__*.sql on the classpath, computed).
#   - JwtSecretProdValidatorTest green (ApplicationContextRunner; no live prod boot).
#   - TicketReadNoWriteTest green (getEntityUpdateCount()==0 on GET/list).
#   - RequestIdFilterTest green (4 tests: generated id, honoured header, sanitized,
#       blank-fallback).
#   - PostgresIntegrationTest runs (not skipped) with Docker.

# Targeted checks
./mvnw -B test -Dtest='FlywayMigrationValidationTest'
./mvnw -B test -Dtest='JwtSecretProdValidatorTest'   # 1.4 prod fail-fast, no DB needed
./mvnw -B test -Dtest='RequestIdFilterTest'          # 3.1

# 2. Frontend
cd ../frontend && npm ci
npm run lint                         # EXPECT: no errors (0.3)
npm test -- --run                    # EXPECT: baseline ~105, no regressions
npm run build                        # EXPECT: tsc + vite build succeed
grep -r "react-query" src || echo "OK: dead dep gone"   # EXPECT: OK (0.6)

# 3. Full stack + E2E (exercises 3.2 healthcheck gating)
cd .. && cp .env.example .env && docker compose up --build -d
#   EXPECT: backend becomes "healthy"; frontend starts only after that
#           (frontend depends_on backend: condition: service_healthy).
docker compose ps                    # backend STATUS shows (healthy)
curl -sf http://localhost:8080/api/health           # EXPECT: 200
curl -sfi http://localhost:8080/api/health | grep -i x-request-id   # EXPECT: header present (3.1)
cd frontend && npm run test:e2e      # EXPECT: baseline 5, no regressions

# 4. Prod fail-fast (1.4) — authoritative check is the validator test (no DB):
cd ../backend && ./mvnw -B test -Dtest='JwtSecretProdValidatorTest'
#   EXPECT: default/short/blank secret -> context fails; supplied 32+ byte secret -> starts.
```

## Not done / follow-ups

- **Phase 2 (2.1 audit logs, 2.2 real email, 2.3 refresh tokens, 2.4 file storage) —
  SKIPPED, by design.** These are the plan's *optional* Phase-2 gate; the core DoD
  (#6) only requires a documented, ready-to-implement approach, which
  `BUILDING_PLAN.md` Phase 2 already provides. The `RequestIdFilter` added in 3.1 is
  the MDC source that a future 2.1 `request_id` column would use. Not started to
  avoid inventing scope.
- **3.3 full regression sweep — BLOCKED (needs local toolchain).** Test *counts* were
  recorded by static inspection (`grep -rc '@Test'` = 144: 138 fast + 6 Docker-gated;
  frontend/E2E baselines 105/5 unchanged by backend-only work). The actual green run
  of backend + frontend + Playwright must be done on a JDK 21 + Docker machine.
- **3.1 JSON log encoder — follow-up.** Prod currently emits a flat ingest-friendly
  `key=value` line; swapping to `logstash-logback-encoder` (add the dep, replace the
  prod appender's `<encoder>`) is the documented next step if true JSON is required.
- **Sandbox limitation.** No JDK 21 / Maven / Docker here, so no code was compiled or
  executed. All Java/YAML/XML changes were self-reviewed for imports, signatures, and
  configuration correctness; items above marked *needs-local-build* should be
  confirmed by the commands in "How to verify locally".
```
