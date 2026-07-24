# Sakai Full-Stack Auth App

A small but complete web application with **login, logout, and a protected dashboard**, built with a **Spring Boot** (Java 21) JWT backend and the **Sakai-NG** (Angular 21 + PrimeNG 21) admin template as the frontend.

## Architecture

```
Browser ──► Angular (Sakai-NG, :4200) ──HTTP+JWT──► Spring Boot API (:8080) ──► H2 (file DB)
             • login page                            • POST /api/auth/login  (issues JWT)
             • auth guard on routes                  • GET  /api/auth/me
             • HTTP interceptor (Bearer)             • POST /api/auth/logout
             • dashboard (live stats)                • GET  /api/dashboard/stats (protected)
```

- **Stateless JWT auth**: the backend issues an HS256 token on login; the SPA stores it in `localStorage` and attaches it as a `Bearer` token on every request via an HTTP interceptor. Logout is client-driven (the token is discarded).
- **Route protection**: an Angular `authGuard` blocks the dashboard for unauthenticated users; a JSON `401` from the API tears the session down and redirects to login.
- **Passwords** are stored as BCrypt hashes; two demo accounts are seeded on first startup.

## Tech stack

| Layer     | Choice                                                                 |
|-----------|------------------------------------------------------------------------|
| Frontend  | Angular 21 (zoneless), PrimeNG 21 + Aura theme, Tailwind 4 (Sakai-NG)   |
| Backend   | Spring Boot 4.1, Spring Security 7, Spring Data JPA                     |
| Auth      | JWT (JJWT 0.12), BCrypt                                                 |
| Database  | H2 (file-based, `backend/data/sakaidb`)                                 |
| Build     | Maven Wrapper (`mvnw`), Angular CLI                                     |

## Project layout

```
primeNG/
├── backend/         Spring Boot API (Maven)
├── sakai-ng/        Angular frontend (Sakai template)
└── src/ (+ root)    Original Angular verification scaffold (not used by the app; safe to delete)
```

## Prerequisites

- **JDK 21** (`JAVA_HOME` set)
- **Node.js** 20+ and npm
- The frontend uses a git submodule for its assets. If you cloned fresh:
  `cd sakai-ng && git submodule update --init --recursive`

## Running locally

Start the **backend** (first run downloads dependencies):

```bash
cd backend
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
# API on http://localhost:8080
```

Start the **frontend** in a second terminal:

```bash
cd sakai-ng
npm install
npm start
# App on http://localhost:4200
```

Open **http://localhost:4200** — you'll be redirected to the login page.

## Demo accounts

| Role  | Email             | Password   |
|-------|-------------------|------------|
| Admin | `admin@sakai.dev` | `admin123` |
| User  | `user@sakai.dev`  | `user123`  |

## API reference

| Method | Endpoint               | Auth   | Description                          |
|--------|------------------------|--------|--------------------------------------|
| POST   | `/api/auth/login`      | Public | Authenticate, returns JWT + user     |
| GET    | `/api/auth/me`         | Bearer | Current authenticated user           |
| POST   | `/api/auth/logout`     | Public | Acknowledge logout (stateless)       |
| GET    | `/api/dashboard/stats` | Bearer | Dashboard figures                    |
| GET    | `/actuator/health`     | Public | Health check                         |
| —      | `/h2-console`          | Public | H2 web console (dev)                 |

Example:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@sakai.dev","password":"admin123"}'
```

## End-to-end test

A Playwright script (`scratchpad/e2e.mjs`, generated during development) exercises the whole flow
headlessly — guard redirect, invalid-password error, login, dashboard data, logout, and re-guarding.
All 15 assertions pass against the running stack.

## Configuration & production notes

- **JWT secret**: dev default lives in `backend/src/main/resources/application.yml`. Override in
  production with the `APP_JWT_SECRET` environment variable (≥ 256-bit).
- **CORS**: allowed origins are set via `app.cors.allowed-origins` (defaults to `http://localhost:4200`).
- **Database**: swap the H2 `spring.datasource` settings for PostgreSQL/MySQL for a real deployment;
  the JPA layer is database-agnostic.
- **Frontend API URL**: `sakai-ng/src/environments/environment.ts` (`apiUrl`).
- **Build for production**: `cd sakai-ng && ng build` (frontend) and `cd backend && ./mvnw package`
  (produces a runnable `backend/target/backend-0.0.1-SNAPSHOT.jar`).
