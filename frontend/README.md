# ClientFlow Frontend

React/TypeScript frontend workspace for the manager, staff, and client dashboards.

## Stack

- **React** — UI library (React 18)
- **Vite** — dev server and build tool
- **TypeScript** — typed application code
- **MUI (Material UI)** — component library and theming

> **Requires Node `^20.19.0 || >=22.12.0` / npm.** The Vite 8/Vitest toolchain
> needs Node 20.19+ on the v20 line or 22.12+ on v22 and newer (enforced by the
> `engines` field in `package.json`).

## Environment Variables

| Variable | Purpose | Default |
| --- | --- | --- |
| `VITE_API_BASE_URL` | Base URL the API client prefixes onto request paths. Leave empty to send requests to the same origin and let the dev proxy forward `/api`. | `""` (same origin) |
| `VITE_PROXY_API_TARGET` | Backend target that the Vite dev server proxies `/api` requests to. | `http://localhost:8080` |

Copy `.env.example` to `.env` (or `.env.local`) to set these locally.

### Development (`npm run dev`)

Leave `VITE_API_BASE_URL` empty. The API client sends `/api` requests to the
same origin, and the Vite dev server proxies them to `VITE_PROXY_API_TARGET`
(default `http://localhost:8080`). Point `VITE_PROXY_API_TARGET` at your running
backend if it listens elsewhere.

### Deployed frontend environments

Set `VITE_API_BASE_URL` to the backend origin (e.g. `https://api.example.com`)
so the built bundle calls the API directly. Alternatively, leave it empty and
configure a same-origin reverse proxy that forwards `/api` to the backend.
`VITE_PROXY_API_TARGET` is only used by the dev server and has no effect on
production builds.

### Client-side routing on static hosts

Routes are served with `BrowserRouter`, so deep links like `/status` are handled
in the browser and have no matching file on disk. A static host must rewrite
unknown paths back to `index.html` (SPA fallback) so the app can render the
route; without this rewrite, refreshing or directly visiting `/status` returns a
404.

## Commands

| Command | Description |
| --- | --- |
| `npm install` | Install dependencies. |
| `npm run dev` | Start the Vite dev server (with the `/api` proxy). |
| `npm run build` | Type-check and build the production bundle. |
| `npm test -- --run` | Run the Vitest unit suite once (105 tests). |
| `npm run test:e2e` | Run Playwright E2E tests (5 tests, Chromium). |
| `npm run test:e2e:headed` | Run Playwright E2E tests in headed mode (for debugging). |

## Playwright E2E Tests

E2E tests live in `frontend/e2e/`. They require both the backend and frontend
to be running and reachable.

The base URL defaults to `http://127.0.0.1:5173`. Override it with the
`PLAYWRIGHT_BASE_URL` environment variable:

```bash
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5173 npm run test:e2e
```

**Quick setup for local E2E:**

```bash
# From the project root — start the full stack via Docker Compose:
docker compose up --build -d
# Then in the frontend directory:
npm run test:e2e
```

On failure, Playwright saves traces, screenshots, and videos to
`frontend/test-results/` for diagnosis.

## Routes

| Route | Page | Description |
| --- | --- | --- |
| `/` | Home | Landing page. |
| `/status` | System Status | Live check of the backend health contract. |

The `/status` page calls the backend `/api/health` endpoint through the API client. In development, `/api` requests are forwarded to `VITE_PROXY_API_TARGET` by the Vite dev proxy; in other environments they are prefixed with `VITE_API_BASE_URL`.
