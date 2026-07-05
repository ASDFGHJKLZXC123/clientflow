# ClientFlow Local Setup

This guide covers running ClientFlow locally, both via Docker Compose and as
separate backend/frontend processes for development.

## Prerequisites

- **Docker** (with Docker Compose) — for the containerized stack.
- **Java 21 (JDK)** — required to build and run the backend.
- **Maven wrapper included — no system Maven needed.** The backend ships
  `backend/mvnw` (and `mvnw.cmd`) with the Maven version pinned in
  `backend/.mvn/wrapper/maven-wrapper.properties`. Use `./mvnw` for all backend
  builds, runs, and tests; it downloads the pinned Maven 3.9.x on first use.
- **Node `^20.19.0 || >=22.12.0` / npm** — for the frontend dev server, tests,
  and build. The Vite 8/Vitest toolchain requires Node 20.19+ on the v20 line or
  22.12+ on v22 and newer.

> **The wrapper must run on JDK 21.** Building with JDK 17 (or any JDK older than
> 21) fails with `error: release version 21 not supported`. If you hit that error,
> point `JAVA_HOME` at a JDK 21 install and confirm with `java -version` and
> `./mvnw -v` (check the "Java version" line Maven reports).

## Run the full stack with Docker Compose

1. Copy the example environment file and adjust values if needed:

   ```bash
   cp .env.example .env
   ```

   Docker Compose reads this file for variable interpolation. The defaults in
   `docker-compose.yml` match `.env.example`, so the stack also works before
   customization. Use `POSTGRES_HOST_PORT` if you need to expose Postgres on a
   different host port; the backend still connects to the Postgres container on
   port `5432`.

2. Build and start all services (Postgres, backend, frontend):

   ```bash
   docker compose up --build
   ```

3. Check the backend health endpoint:

   <http://localhost:8080/api/health>

4. Open the frontend and sign in:

   - Status page (no login required): <http://localhost:5173/status>
   - Login page: <http://localhost:5173/login> — sign in with a
     [demo account](#demo-accounts) (the page also has one-click fill buttons).
   - Dashboard (requires login): <http://localhost:5173/dashboard>

## Demo accounts

Authentication is seeded locally by the Flyway migration
`V2__seed_demo_accounts.sql`. These are throwaway portfolio logins, not real
secrets. The password for **every** demo account is `Password123!`.

| Role | Email | Organization |
| --- | --- | --- |
| Platform Admin | `admin@clientflow.local` | ClientFlow Platform |
| Company Manager | `manager@acme.test` | Acme Consulting |
| Staff | `staff@acme.test` | Acme Consulting |
| Client | `client@acme.test` | Acme Consulting |

A second organization, **Globex Support**, is also seeded so you can see org
isolation in action — `manager@globex.test`, `staff@globex.test`, and
`client@globex.test` (same `Password123!` password).

## Run the backend locally

**PostgreSQL must be running before you start the backend.** On startup the
backend connects to the database and Flyway runs its migrations against it, so a
reachable Postgres is required — the backend will fail to start without one. Use
either:

- **Docker Compose Postgres** — start just the database service:

  ```bash
  docker compose up postgres
  ```

- **A local PostgreSQL install** — provide connection settings via the
  `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, and
  `POSTGRES_PASSWORD` environment variables. These must match what the backend's
  `application.yml` expects; its defaults are host `localhost`, port `5432`,
  database `clientflow`, user `clientflow`, password `clientflow_dev_password`.
  Override any of them in your environment to point at a different instance.

With Postgres reachable, start and test the backend:

```bash
cd backend
./mvnw spring-boot:run   # start the backend (must run on JDK 21); Flyway migrates on startup
./mvnw test              # run backend tests
```

The backend serves the health endpoint at `/api/health` on port `8080`.

## Run the frontend locally

```bash
cd frontend
npm install           # install dependencies
npm run dev           # start the Vite dev server on port 5173
npm test              # run frontend tests
npm run build         # produce a production build
```

The frontend status page is served at `/status` (e.g.
`http://localhost:5173/status`). Sign in at `/login` with a
[demo account](#demo-accounts) to reach the protected `/dashboard`. The dev
server proxies API calls to the backend's `/api/health` and auth endpoints on
port `8080`, so the backend must be running for login to work.

## Ticket workflow smoke test (Capstone 3)

After signing in, you can walk through the ticket workflow manually to confirm
Capstone 3 is working end to end.

1. Sign in as `client@acme.test` (Client). Go to `/tickets/new` and create a
   ticket (fill in title, description, category, priority). Confirm it appears
   in the ticket list at `/tickets` with status `NEW`.

2. Sign in as `manager@acme.test` (Company Manager). Go to `/tickets` and open
   the ticket created in step 1. Use the assign control to assign it to
   `staff@acme.test`. Confirm the status changes to `ASSIGNED`.

3. Sign in as `staff@acme.test` (Staff). Go to `/tickets` and open the assigned
   ticket. Use the status control to transition it to `IN_PROGRESS`, then to
   `READY_FOR_REVIEW`, then to `RESOLVED`. Confirm each transition is accepted.

4. Confirm an invalid transition is rejected: while on the ticket detail page,
   attempt to set status back to `NEW` (it should not be offered) or try an
   invalid direct API call — `POST /api/tickets/{id}/status` with
   `{ "status": "NEW" }` should return `400 Bad Request`.

5. Sign in as `admin@clientflow.local` (Platform Admin). Confirm no "New
   Ticket" link appears in the nav and that `/tickets/new` redirects to the
   dashboard.

## Comment and internal note smoke test (Capstone 4)

These steps verify the comment thread and internal-note privacy.

1. Sign in as `staff@acme.test` (Staff). Open any ticket. Scroll to the comment
   thread. Post an `INTERNAL` note (e.g. "Internal: checking CSS breakpoint").
   Then post a `CLIENT_VISIBLE` comment (e.g. "We are looking into this.").
   Confirm both comments appear in the thread with the correct visibility badge.

2. Sign in as `client@acme.test` (Client). Open the same ticket. Confirm only
   the `CLIENT_VISIBLE` comment is shown — the internal note must not appear.

3. Sign in as `manager@acme.test` (Company Manager). Open the same ticket.
   Confirm both the internal note and the client-visible comment are shown.

4. Sign in as `admin@clientflow.local` (Platform Admin). Open any ticket.
   Confirm the comment thread is visible but no comment composer is shown (the
   platform admin cannot create comments).

5. To verify API-level enforcement: as a client, call
   `POST /api/tickets/{id}/comments` with `{ "body": "test", "visibility": "INTERNAL" }`.
   The response should be `403 Forbidden`.

## Weekly report smoke test (Capstone 7)

These steps verify the weekly report generator end to end.

1. Sign in as `manager@acme.test` (Company Manager). Navigate to `/reports/weekly`.
   Confirm the Reports nav item is visible and the page loads a client selector.

2. Select "Acme Client" from the client selector. Set `periodStart` to the Monday
   of the current week and `periodEnd` to today. Click **Generate Weekly Report**.
   Confirm a Markdown preview appears with the sections: Resolved This Week, In
   Progress, Blocked, Waiting on Client, Next Steps.

3. Confirm the report history table at the bottom of the page shows the saved
   report row with the period and generated-by name.

4. Use the **Copy** button and paste into a text editor to verify the full
   Markdown is copied. Use the **Download Markdown** button and confirm a `.md`
   file is saved.

5. Sign in as `client@acme.test` (Client). Navigate to `/reports/weekly`.
   Confirm the route is not accessible (redirected) or that the API returns `403`.

6. To verify API-level enforcement: call
   `GET /api/reports/weekly` as a `CLIENT_USER` bearer token — the response
   should be `403 Forbidden`.

## Notification job history smoke test (Capstone 8)

These steps verify that notification events are recorded and the simulated
delivery worker runs. **There is no real email delivery and no Mailpit service.**
Local proof of delivery is the notification job history visible via the API and
the `/notifications` page.

1. Sign in as `manager@acme.test` (Company Manager). Confirm the **Notifications**
   nav item is visible. Navigate to `/notifications`. The page should load a table
   of notification job records.

2. Create a ticket as `client@acme.test` (Client). Sign back in as the manager
   and reload `/notifications`. A `NEW_TICKET_SUBMITTED` job should appear. After
   assignment, a `TICKET_ASSIGNED` job should appear. After a `CLIENT_USER`
   posts a `CLIENT_VISIBLE` comment, a `CLIENT_COMMENT_ADDED` job should appear
   with the assignee as recipient.

3. Confirm that recently created jobs show `status: SENT` (the `NotificationWorker`
   runs on a schedule and marks `PENDING` jobs `SENT`). If the worker has not
   fired yet, wait a few seconds and reload.

4. Sign in as `client@acme.test` (Client). Confirm that `/notifications` is
   **not** accessible — you should be redirected to `/dashboard` and the
   Notifications nav item should not appear.

5. To verify API-level enforcement: call `GET /api/notifications` with a
   `CLIENT_USER` bearer token — the response should be `403 Forbidden`.

## Attachment metadata smoke test (Capstone 8)

These steps verify that attachment metadata can be created and listed.
**No binary upload or file storage takes place.**

1. Sign in as `manager@acme.test` (Company Manager). Open any ticket at
   `/tickets/:id`. Scroll to the **Attachments** section. Confirm the list loads
   (may be empty).

2. Fill in the create form with a non-blank `fileName` (e.g. `report.pdf`),
   `contentType` (e.g. `application/pdf`), `sizeBytes` (e.g. `2048`), and
   `storagePath` (e.g. `uploads/acme/report.pdf`). Submit the form. Confirm the
   new record appears in the attachments list.

3. Sign in as `client@acme.test` (Client). Open one of your own tickets.
   Confirm the Attachments section is visible and the create form is accessible.

4. Sign in as `admin@clientflow.local` (Platform Admin). Open any ticket.
   Confirm the Attachments section lists existing records but **no create form
   is shown** — `PLATFORM_ADMIN` cannot create attachment records.

5. To verify API-level enforcement: call
   `POST /api/tickets/{id}/attachments` with a `PLATFORM_ADMIN` bearer token —
   the response should be `403 Forbidden`.

## Running all test suites (Capstone 9)

### Backend tests

```bash
cd backend
env JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
  ./mvnw test
```

Baseline: 126 `@Test` methods (123 fast H2 + 3 Docker-gated). The
Testcontainers-backed tests — `PostgresIntegrationTest` (seed/FK checks) and
`FlywayMigrationValidationTest` (proves all `V*__*.sql` migrations apply +
validate on real Postgres) — are skipped when Docker is unavailable; with Docker
they run and validate Flyway + seeded data against real Postgres. This hardening
pass added further tests; see
[ClientFlow_IMPLEMENTATION_NOTES.md](../../Building%20Plans/ClientFlow_IMPLEMENTATION_NOTES.md)
for current observed counts.

### Frontend unit tests

```bash
cd frontend
npm ci
npm run lint        # ESLint (flat config): typescript-eslint + react-hooks + react-refresh
npm test -- --run   # 105 tests (baseline)
npm run build       # type-check + production bundle
```

### Playwright E2E (requires running stack)

Start the stack first:

```bash
docker compose up --build -d
```

Wait for the backend health endpoint to return `200`, then:

```bash
cd frontend
npm run test:e2e
# or with an explicit base URL:
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5173 npm run test:e2e
```

5 Chromium E2E tests cover login, ticket creation, manager assignment, staff
internal and client-visible comments, client comment privacy, and weekly report
generation.

Tear down after testing:

```bash
docker compose down -v
```

### Docker Compose smoke test

```bash
cp .env.example .env
docker compose up --build
```

Verify:
- Backend health: `curl http://localhost:8080/api/health`
- Frontend reachable: open `http://localhost:5173/login`

## Notes

- This document covers local setup only. Authentication, roles, org isolation,
  the ticket workflow, ticket comments/internal notes, SLA tracking, the
  dashboard/workload view, the weekly report generator, notifications, and
  attachment metadata are all implemented (see above).
- Notifications are simulated — no real email is sent. The local proof is job
  history with `status: SENT` in the `/notifications` page and API.
- Attachments store metadata only — no actual file content is uploaded, stored,
  or served.
