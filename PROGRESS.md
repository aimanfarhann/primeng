# PROGRESS

Running log of each phase: what was built, what passed, what was deferred, what the next phase needs.

---

## Phase 0 — Audit and align ✅

**Built**
- `ARCHITECTURE.md` — audit of the pre-existing app (read from files).
- `DECISIONS.md` — 13-row conflict table (code vs spec) + ambiguity resolutions.
- `docker-compose.yml` — PostgreSQL 16 (`sakai/sakai/sakai`, healthchecked). MailHog deferred to Phase 1.
- **DB migration H2 → PostgreSQL 16**: dropped `spring-boot-h2console` + `com.h2database:h2`; added `postgresql`, `spring-boot-starter-flyway`, `flyway-database-postgresql`, `com.github.f4b6a3:uuid-creator:6.1.1`.
- **Flyway owns the schema**: `V1__baseline.sql` (users table), `ddl-auto: validate`.
- **UUID v7 + audit + optimistic lock**: `common/BaseEntity` (UUID v7 via uuid-creator in `@PrePersist`, `created_at`/`updated_at`, `@Version`). `User` now extends it.
- **User model aligned**: `password`→`passwordHash`, `enabled:boolean`→`status:UserStatus{ACTIVE,DISABLED}`, role enum `{USER}`→`{CUSTOMER}`, added `emailVerifiedAt`; kept `name` (topbar uses it).
- **Auth upgraded to access + refresh**: `JwtService` issues ACCESS (15m, `roles`+`type` claims) and REFRESH (7d, `type` claim) tokens; `JwtAuthenticationFilter` accepts only ACCESS. `AuthController` login issues access (body) + refresh (httpOnly `SameSite=Lax` cookie, path `/api/auth`); `POST /api/auth/refresh` rotates; `POST /api/auth/logout` clears the cookie. BCrypt strength 12.
- **Frontend aligned**: `AuthUser.id` number→string (UUID), role `USER`→`CUSTOMER`; auth calls use `withCredentials`.
- Deleted the unused root Angular verification scaffold (documented in DECISIONS); flattened `sakai-ng` into the monorepo (removed its clone `.git`/submodule so `src/assets` are tracked as plain files).

**Passed (gate)**
- Backend boots on PostgreSQL: Flyway applies V1, Hibernate `validate` passes, seeds admin@sakai.dev (ADMIN) + user@sakai.dev (CUSTOMER).
- API verified via curl: login → 15m access token + refresh cookie; `/me`, `/dashboard/stats` with token → 200; `POST /refresh` (cookie) → 200; refresh token rejected as bearer → 401; Postgres shows **UUID v7** ids.
- Browser E2E (Playwright, `scratchpad/e2e.mjs`): **15/15 pass** — guard redirect, wrong-password error, login, dashboard live data, logout, re-guard, no JS errors.

**Deferred**
- `BackendApplicationTests.contextLoads` `@Disabled` until Phase 1 (Testcontainers-PG).
- RFC 7807 error format, CORS review, MapStruct, springdoc, MailHog, `dev.sh` → Phase 1.
- Frontend 401→refresh-retry interceptor → Phase 2 (refresh rotation).
- CSRF stays off (bearer-header auth + SameSite cookie); revisit Phase 2/5. See DECISIONS #13.

**Gotcha for next phases**
- Boot 4.1 splits autoconfig into modules: Flyway needs **`spring-boot-starter-flyway`** (bare `flyway-core` does not autoconfigure). Expect the same pattern for other integrations.

**Phase 1 needs**: extend compose with MailHog; add springdoc, MapStruct, Testcontainers; convert errors to RFC 7807; `dev.sh` one-command up; re-enable the context test on Testcontainers.
