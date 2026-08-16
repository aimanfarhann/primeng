# ARCHITECTURE.md — Existing application (Phase 0 audit)

Snapshot of what exists **on disk** before ecommerce work begins. Derived by reading the files, not from memory.

## Repository layout

```
primeNG/
├── backend/        Spring Boot API (Maven, Java 21, Boot 4.1.0)
├── sakai-ng/       Angular 21 frontend (Sakai template, PrimeNG 21, Tailwind 4)
├── src/ + root     Original Angular verification scaffold — unused by the app
└── SPEC.md         This build spec
```

## Backend

**Build/run:** Maven Wrapper. `cd backend && ./mvnw spring-boot:run` → http://localhost:8080. Boot 4.1.0, Spring Security 7.

**Dependencies (pom.xml):** `spring-boot-starter-webmvc`, `-security`, `-data-jpa`, `-validation`, `-actuator`, `spring-boot-h2console`, `com.h2database:h2` (runtime), `io.jsonwebtoken:jjwt-{api,impl,jackson}:0.12.6`. Test: split Boot 4 `-*-test` starters.
**Missing vs spec:** PostgreSQL driver, Flyway, MapStruct, springdoc-openapi, Testcontainers.

**Database:** H2 **file** DB at `backend/data/sakaidb`. `spring.jpa.hibernate.ddl-auto: update` (Hibernate owns the schema). H2 console at `/h2-console`. No migrations.

**Entities (1):**

| Entity | Table | ID | Fields |
|--------|-------|----|--------|
| `User` | `users` | `Long` (IDENTITY) | `name`, `email` (unique), `password` (BCrypt hash), `role` (enum, EnumType.STRING), `enabled` (boolean), `createdAt` (Instant) |

`Role` enum = `{ ADMIN, USER }`. No `Address`, no audit `updatedAt`/`version`, no `status`, no `emailVerifiedAt`.

**Auth mechanism:** Single **HS256 JWT**, 24h expiry (`app.jwt.expiration-ms: 86400000`), subject = email, `roles` claim. No refresh token. Token returned in the login response body; the SPA stores it in `localStorage` and sends `Authorization: Bearer`. Stateless (`SessionCreationPolicy.STATELESS`). CSRF disabled. BCrypt default strength (10). `AuthenticationManager` via `AuthenticationConfiguration`. `RestAuthenticationEntryPoint` returns JSON 401 for unauthenticated access.

**Endpoints:**

| Method | Path | Auth | Notes |
|--------|------|------|-------|
| POST | `/api/auth/login` | public | `{email,password}` → `{token, tokenType, expiresInMs, user}` |
| GET | `/api/auth/me` | bearer | current user |
| POST | `/api/auth/logout` | public | stateless ack |
| GET | `/api/dashboard/stats` | bearer | demo figures; `customers` = real user count |
| GET | `/actuator/health,info` | public | actuator |
| — | `/h2-console` | public | dev DB console |

**Layers:** `user/` (User, Role, UserRepository), `security/` (JwtService, JwtAuthenticationFilter, ApplicationUserDetailsService, RestAuthenticationEntryPoint), `config/` (SecurityConfig, DataInitializer), `auth/` (AuthController, dto: LoginRequest, AuthResponse, UserDto), `dashboard/` (DashboardController, DashboardStats), `web/` (ApiError, GlobalExceptionHandler). Error handling is a custom `ApiError` record (not RFC 7807).

**Seed:** `DataInitializer` (CommandLineRunner) seeds `admin@sakai.dev/admin123` (ADMIN) and `user@sakai.dev/user123` (USER), idempotent.

**Tests:** only `BackendApplicationTests.contextLoads()` (Boot context load; needs a DB).

## Frontend (sakai-ng)

**Build/run:** `npm start` → http://localhost:4200. Angular 21 zoneless, PrimeNG 21 + Aura, Tailwind 4. `@/*` → `src/*` path alias.

**Auth wiring (added this session, working):**
- `core/auth/auth.service.ts` — signals (`currentUser`, `isAuthenticated`), login/logout, JWT + user in `localStorage`.
- `core/auth/auth.interceptor.ts` — attaches Bearer; on 401 clears session and routes to `/auth/login`. (No refresh-retry yet.)
- `core/auth/auth.guard.ts` — `authGuard` CanActivateFn, redirects unauthenticated to login.
- `core/auth/auth.models.ts` — `AuthUser { id:number, name, email, role:'ADMIN'|'USER' }`.
- `core/dashboard/dashboard.service.ts` — GET stats.
- `environments/environment.ts` — `apiUrl: http://localhost:8080/api`.

**Routes (`app.routes.ts`):** layout route `''` (guarded by `authGuard`) → `AppLayout` with children `''` (Dashboard), `uikit`, `documentation`, `pages`; plus `landing`, `notfound`, `auth/*` (login/access/error). `app.config.ts` provides router, HttpClient (fetch + authInterceptor), zoneless CD, PrimeNG Aura.

**Login/topbar/dashboard:** `pages/auth/login.ts` (real form → AuthService), `layout/component/app.topbar.ts` (shows user name + Sign Out), `pages/dashboard/components/statswidget.ts` (live backend stats). Sakai demo pages (uikit, crud, landing) still present.

**Guards:** single `authGuard`. No customer/admin separation yet.

## Gaps vs spec (summary — see DECISIONS.md for resolutions)

DB (H2→PG16), schema (ddl-auto→Flyway), IDs (Long→UUID v7), User model (`password`→`passwordHash`, `enabled`→`status`, role `USER`→`CUSTOMER`, add `emailVerifiedAt`), audit columns (`updatedAt`,`version`), auth (single token→access+refresh cookie), error format (ApiError→RFC 7807), BCrypt strength (→12). Plus everything ecommerce (Phases 1–7).
