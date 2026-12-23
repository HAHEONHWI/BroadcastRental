# BroadcastRental development instructions

## Structure and stack
- `broadDGSW-Web/`: React 19, TypeScript, Vite, Tailwind CSS, React Router, TanStack Query. Shared API client in `src/api/`, session state in `src/auth/`, screens in `src/pages/`, shared UI in `src/components/`.
- `Backend/`: Java 21, Spring Boot 4, Spring Security, JPA, PostgreSQL, Flyway. Feature packages under `src/main/java/com/dgsw/rental/`; integration tests under `src/test/java/`.
- `docker-compose.yml`, `deploy/Caddyfile`, `broadDGSW-Web/nginx.conf`: deployment. `.github/workflows/`: CI and container images.

## Commands
- Requirements: Java 21, Node 24, Docker.
- Start development DB: `docker compose up -d db`.
- Backend: `cd Backend && ./gradlew bootRun` (port 8080).
- Frontend: `cd broadDGSW-Web && npm ci && npm run dev` (port 5173; proxies `/api` to backend).
- Frontend checks: `cd broadDGSW-Web && npm run lint && npm run test:unit && npm run build`.
- Backend tests: `cd Backend && ./gradlew test` (Docker required for Testcontainers). Use `./gradlew test --rerun` when a fresh execution is needed.
- Browser tests: `cd broadDGSW-Web && npm run test:e2e` (local backend and seeded DB required). Desktop Chromium and mobile Chromium run sequentially against the same DB. Use `E2E_PORT=5174` if 5173 is occupied. Tests create local accounts and rentals.
- API mock browser regressions need no backend or DB: `cd broadDGSW-Web && npm run test:e2e -- e2e/auth-isolation.spec.ts e2e/service-improvements.spec.ts`.
- API types: run development backend, then `cd broadDGSW-Web && npm run gen:api`.
- Without a DB, export the actual controller/DTO contract with `cd Backend && ./gradlew test --tests com.dgsw.rental.ApiSchemaTests`, then run `cd ../broadDGSW-Web && npx openapi-typescript ../Backend/build/openapi.json -o src/api/schema.d.ts`.

## Development rules
- Read relevant source and tests first. Reuse existing layers and components; keep changes small and related to the request.
- Keep desktop and mobile flows working. Preserve Korean UI copy and keyboard accessibility.
- Keep new TypeScript code typed and reuse existing `ApiError`/API helpers. Do not hand-edit generated `src/api/schema.d.ts`; regenerate after API changes.
- Backend owns authentication, authorization, reservation state and availability checks. Never rely on frontend guards for security.
- Session authentication requires CSRF protection. Preserve secure cookie settings for `prod`; never commit credentials or `.env`.
- Account security changes increment `auth_version`; lock account writes and validate session freshness before authorization. Password changes keep only the changing device authenticated with a refreshed principal.
- Reserve account and connection-source login budgets before password verification. Do not trust raw forwarded IP headers. The current limiter is per process; multiple backend replicas need a shared limiter.
- Expired, unreturned rentals hold physical units through `RETURN_REQUESTED` until staff confirms return. Reuse the effective-overdue predicate in inventory, counts, filters and reminders.
- Check availability for the selected rental period; current stock must not block future reservations. Rental history uses server pagination and status filters. Show loading, failure with retry, and empty results separately.
- Send reservation approval notifications only after the approval transaction commits. Respect notification settings and configured delivery channels.
- Urgent rentals are denied by default, including accounts without a department and administrators. Only an explicitly allowed direct department grants access; parent permission does not apply to children. Check the current DB setting when creating every urgent reservation.
- On identity changes, clear private query caches and reject old asynchronous results. Scope personal query keys to user IDs. Keep exported CSV text inert in spreadsheets.
- Add new Flyway migrations for schema changes; never rewrite an applied migration. Store timestamps consistently and display rental times in `Asia/Seoul`.
- Verify changed behavior with relevant tests, lint, types or build. Report failed/unrun checks explicitly.
- Local demo accounts are for development only. Never enable the `local` profile in production.

## Git rules
- Existing remote: `origin`, `https://github.com/HAHEONHWI/BroadcastRental.git`; default branch `master`.
- Check `git status` and `git remote -v` before work. Preserve unrelated edits.
- New work branches use `codex/<short-description>` unless the user requests another name.
- Do not commit or push without user authorization. Confirm destructive operations, history rewrites and production deployment first.
- All Git commit messages use `prefix: description`, short and specific.
- Allowed prefixes: `feat` (feature), `fix` (bug), `refactor`, `docs`, `style`, `test`, `chore`, `perf`, `ci`, `build`.

## Deployment
- Follow `README.md` and `.env.example`; use `prod` behind HTTPS with explicit DB/admin credentials.
- Container images build after CI passes on `master`. Production deployment needs explicit approval.
- Back up PostgreSQL and uploaded photos before migrations or deployment. Never delete existing databases or volumes without confirmation.

Update this file when project-wide development rules change. `CLAUDE.md` only points here.
