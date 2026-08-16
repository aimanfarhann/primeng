# AGENTS.md — Sakai E-commerce Engineering Guide

## Project overview

This repository contains a full-stack e-commerce platform designed for the Malaysian market.

The application includes:

- A public customer storefront
- Customer authentication and account management
- Product discovery, search, filtering, reviews, and wishlists
- Guest and authenticated shopping carts
- Checkout, coupons, shipping, tax, and payments
- Order tracking, invoices, refunds, and returns
- An administrative back office
- Inventory, reporting, notifications, and audit logging

Malaysia-specific conventions include:

- Currency: MYR
- Display format: `RM 1,234.56`
- Time zone: `Asia/Kuala_Lumpur`
- Configurable SST-style taxation

## Repository layout

```text
primeNG/
├── backend/              Java/Spring Boot REST API
├── sakai-ng/             Angular storefront and admin application
├── e2e/                  Playwright end-to-end tests
├── docker/               PostgreSQL initialization scripts
├── docs/                 All project Markdown documentation and guidance
│   ├── README.md         Main project documentation
│   ├── SPEC.md           Primary product specification
│   ├── SPEC-2.md         Additional requirements
│   ├── SPEC-3.md         Additional requirements
│   ├── DECISIONS.md      Architectural decisions and trade-offs
│   ├── DESIGN-NOTES.md   UI and implementation notes
│   ├── PROGRESS.md       Implementation history and status
│   └── ARCHITECTURE.md   Historical Phase 0 architecture audit
├── docker-compose.yml    Local infrastructure and API
└── .env.example          Supported environment variables
```

`ARCHITECTURE.md` describes the application before the e-commerce implementation
and may be outdated. Prefer the current source code, migrations, `README.md`,
specifications, and decisions when determining present behavior.

## Technology stack

### Backend

- Java 21
- Spring Boot 4.1
- Spring MVC
- Spring Security
- Spring Data JPA
- PostgreSQL 16
- Flyway
- MapStruct
- JJWT
- springdoc-openapi
- Thymeleaf email templates
- OpenPDF
- Maven Wrapper

### Frontend

- Angular 21
- TypeScript
- PrimeNG 21
- Sakai
- Tailwind CSS 4
- RxJS
- Angular standalone components
- Angular signals
- Functional guards and HTTP interceptors

### Testing and infrastructure

- JUnit
- Spring integration testing
- Testcontainers
- JaCoCo
- Jasmine/Karma
- Playwright
- Docker Compose
- MailHog

## Sources of truth

When documents and implementation disagree, use this priority:

1. The user’s current request
2. Applicable requirements in `SPEC.md`, `SPEC-2.md`, and `SPEC-3.md`
3. Explicit decisions recorded in `DECISIONS.md`
4. Current source code and Flyway migrations
5. `README.md` and operational documentation
6. `PROGRESS.md` and `DESIGN-NOTES.md`
7. Historical information in `ARCHITECTURE.md`

Do not silently resolve a significant conflict. Explain the conflict and follow
the highest-priority source.

## Architecture

The main request path is:

```text
Browser
  → Angular storefront/admin
  → HTTP REST API with JWT authentication
  → Spring Boot services and domain logic
  → JPA repositories
  → PostgreSQL
```

Supporting flows include:

```text
Spring Boot → SMTP → MailHog
Payment provider → signed webhook → payment/order processing
Background jobs → reservation cleanup and notification outbox
Admin uploads → persistent image storage
```

The backend is a modular monolith. Keep business behavior inside the appropriate
domain package rather than introducing cross-domain shortcuts.

Important backend domains include:

- Authentication and users
- Catalogue and collections
- Cart
- Checkout
- Promotions
- Inventory and reservations
- Payments
- Orders
- Returns
- Reviews
- Wishlists
- Notifications
- Invoices
- Reporting
- Administrative auditing

## Core engineering rules

### General

- Make the smallest coherent change that fully satisfies the requirement.
- Preserve existing behavior unless the task explicitly changes it.
- Do not modify unrelated files or overwrite user changes.
- Investigate the existing implementation before introducing a new abstraction.
- Prefer established project patterns over adding another framework or convention.
- Keep documentation synchronized with material behavior or configuration changes.
- Never commit credentials, tokens, production secrets, or customer data.
- Use `.env.example` to document new environment variables with safe local defaults.
- Avoid adding dependencies when the platform or an existing dependency is sufficient.
- Record major architectural trade-offs in `DECISIONS.md`.

### Backend

- Use Java 21 and the repository’s Maven Wrapper.
- Keep controllers thin.
- Put business rules and transaction boundaries in services or domain components.
- Access persistence through repositories.
- Use DTOs at API boundaries; do not expose JPA entities directly.
- Validate incoming requests with Jakarta Validation.
- Return consistent RFC 7807 problem details for API errors.
- Preserve authorization at both route and service levels where appropriate.
- Use `BigDecimal` for monetary calculations.
- Never perform currency calculations with `float` or `double`.
- Treat server-calculated prices, discounts, tax, shipping, and totals as authoritative.
- Use `Instant` for persisted timestamps unless the domain explicitly requires otherwise.
- Apply Malaysia-local presentation only at the appropriate API or UI boundary.
- Avoid hidden database queries from serialization.
- Keep `spring.jpa.open-in-view` disabled.
- Consider concurrency and transaction isolation for stock, payment, and refund changes.

### Database

- Flyway owns the database schema.
- Do not use Hibernate schema generation to introduce schema changes.
- Add a new migration for every schema or production-data change.
- Never edit an already-applied migration merely to change current behavior.
- Keep migrations deterministic and safe for existing installations.
- Add indexes and constraints that enforce important invariants.
- Preserve UUID and audit conventions used by existing entities.
- Test persistence behavior against PostgreSQL, not an in-memory substitute.

### Frontend

- Use Angular standalone components and the existing routing structure.
- Prefer signals for local and shared reactive state where consistent with existing code.
- Keep HTTP and state-management logic in domain services rather than page components.
- Reuse PrimeNG, Sakai, Tailwind utilities, and existing shared components.
- Preserve responsive behavior across mobile and desktop layouts.
- Enforce authentication and admin access with the existing guards.
- Use the existing interceptors for authentication and common API errors.
- Do not trust client-side authorization as the only security boundary.
- Format prices as MYR using the shared price utilities.
- Provide loading, empty, error, and success states for asynchronous screens.
- Maintain labels, keyboard accessibility, focus behavior, and semantic HTML.
- Update route titles, metadata, canonical URLs, or structured data for public SEO pages.

## Authentication and security

The application uses:

- Short-lived JWT access tokens
- Long-lived refresh tokens stored in HTTP-only cookies
- Role-based access for customers and administrators
- Spring Security on the backend
- Angular guards and interceptors on the frontend

Rules:

- Never store refresh tokens in browser-accessible storage.
- Never log passwords, JWTs, API keys, webhook secrets, or reset tokens.
- Treat all client input and payment redirects as untrusted.
- A browser redirect must not mark an order as paid.
- Verify payment webhook signatures before processing events.
- Make webhook handling idempotent.
- Validate uploaded files using content or magic bytes, not only extensions or MIME headers.
- Preserve CORS, cookie, and HTTPS configurability for deployed environments.
- Protect admin operations with backend role checks.
- Keep sensitive error details out of public API responses.

## Commerce invariants

The following behavior must remain authoritative on the server:

- Product and variant availability
- Current price
- Coupon eligibility
- Discount amount
- Tax
- Shipping cost
- Order total
- Stock reservation and deduction
- Payment status
- Refund amount
- Return eligibility

Additional rules:

- Do not infer payment success from the frontend callback.
- Prevent stock from becoming negative.
- Treat checkout, payment callbacks, refunds, and inventory adjustments as retryable.
- Use idempotency where a repeated request could duplicate money or stock movement.
- Record order and return transitions through their state machines.
- Reject illegal status transitions.
- Maintain stock movement and administrative audit histories.
- Preserve order-item and address snapshots so historical orders do not change with the catalogue or user profile.
- Refund and restock operations must remain transactionally consistent.
- Billplz refunds are recorded locally as manual unless a supported provider API is implemented.

## Email and background processing

Transactional email uses an outbox-based workflow.

- Persist the notification event with the related business transaction.
- Send email asynchronously through the outbox drain process.
- Make retries safe and observable.
- Do not send email directly in a way that can invalidate an otherwise successful transaction.
- Keep templates under `backend/src/main/resources/templates/email`.
- Local email must go to MailHog and must not leave the developer machine.
- Scheduled jobs must tolerate repeated execution and concurrent application instances where applicable.

## API conventions

- REST endpoints live under `/api`.
- Swagger UI is available at `/swagger-ui.html`.
- OpenAPI JSON is available at `/v3/api-docs`.
- Use appropriate HTTP methods and status codes.
- Use pagination for potentially large collections.
- Keep response formats stable unless the task authorizes a breaking change.
- Use RFC 7807 problem details for structured failures.
- Document meaningful API changes in OpenAPI annotations or configuration.
- Avoid returning internal exception messages or persistence details.

## Testing requirements

Choose tests based on the affected risk:

- Unit tests for isolated calculations and state rules
- Service tests for business behavior
- Integration tests for security, persistence, transactions, and API contracts
- Concurrency tests for inventory-sensitive changes
- End-to-end tests for important customer and administrator journeys
- Production builds for frontend compilation and template verification

Backend tests use PostgreSQL through Testcontainers, with the documented local
PostgreSQL fallback. Do not replace PostgreSQL coverage with H2.

The backend JaCoCo gate requires at least 70% line coverage for the measured
service and domain code. New behavior should be tested meaningfully rather than
only increasing the percentage.

Critical paths deserving regression tests include:

- Login and token refresh
- Cart merge
- Price and checkout calculations
- Coupon validation
- Concurrent inventory reservation
- Payment webhook verification and idempotency
- Order state transitions
- Refund and restock
- Return eligibility and proportional refunding
- Notification outbox processing
- Admin authorization
- CSV and image validation

## Common commands

### Start the complete local stack

```bash
docker compose up -d
```

Services:

- Frontend: `http://localhost:4200` when started separately
- API: `http://localhost:8080`
- PostgreSQL: `localhost:5432`
- MailHog UI: `http://localhost:8025`

### Run backend locally

```bash
docker compose up -d postgres mailhog
cd backend
./mvnw spring-boot:run
```

On Windows, the repository also provides:

```powershell
./dev.ps1
```

### Run frontend

```bash
cd sakai-ng
npm install
npm start
```

### Verify backend

```bash
cd backend
./mvnw verify
```

### Build frontend

```bash
cd sakai-ng
npm run build
```

### Run frontend unit tests

```bash
cd sakai-ng
npm test
```

### Run end-to-end tests

```bash
cd e2e
npm install
npm test
```

## Verification expectations

Before reporting a change as complete:

1. Inspect the resulting diff.
2. Run the narrowest relevant tests during development.
3. Run broader verification proportional to the change’s risk.
4. Build the affected application when compilation or templates may be impacted.
5. Confirm that migrations work against PostgreSQL when persistence changes.
6. Check both customer and administrator authorization when access rules change.
7. Report tests that were run and their results.
8. Explicitly disclose tests that could not be run and why.

Do not claim that tests passed unless they were actually executed.

## Seeded development data

Default local accounts:

| Role | Email | Password |
|---|---|---|
| Admin | `admin@sakai.dev` | `admin123` |
| Customer | `user@sakai.dev` | `user123` |

These credentials are for local development only. They must not be used in a
deployed environment.

The local database also includes a seeded catalogue and demonstration coupons.
Seeding must remain idempotent.

## Configuration

Use environment variables for deployment-specific values.

Important configuration groups include:

- Database connection
- JWT signing and expiration
- CORS origins
- Tax rate
- Return window
- Reservation lifetime
- Upload storage and limits
- Payment provider and webhook secrets
- Billplz credentials
- SMTP settings
- Backend and frontend base URLs
- Store identity

When introducing configuration:

- Add it to `.env.example`.
- Provide a safe development default only when appropriate.
- Fail fast when a required production integration secret is absent.
- Never print secret values in logs or validation messages.
- Explain operational impact in the relevant documentation.

## Documentation responsibilities

Update documentation when a change affects:

- Setup or prerequisites
- Environment variables
- API behavior
- Database migrations
- Architecture
- Security behavior
- Payment or refund operations
- Background jobs
- Testing commands
- Deployment procedures
- Known limitations

Use the following files appropriately:

- `README.md` for setup and high-level usage
- `DECISIONS.md` for meaningful architectural trade-offs
- `DESIGN-NOTES.md` for UI and design guidance
- `PROGRESS.md` for implementation status when the project workflow requires it
- `docs/` for operational checklists and focused guides

## Git and change discipline

- Preserve unrelated working-tree changes.
- Do not use destructive Git commands unless explicitly requested.
- Keep commits focused if the user requests commits.
- Do not commit generated build directories, secrets, local databases, uploaded test files, or test reports unless intentionally tracked.
- Review changes for accidental formatting churn.
- Avoid changing dependency lockfiles unless dependencies actually changed.
- Mention migration, configuration, and compatibility implications in the handoff.

## Definition of done

A task is complete when:

- The requested behavior is implemented.
- Relevant business rules and security boundaries are preserved.
- The code follows the repository’s established structure.
- Necessary database migrations are included.
- Relevant automated tests pass.
- Affected applications build successfully.
- Configuration and documentation are updated when required.
- No secrets or unrelated changes were introduced.
- Known limitations or unverified areas are clearly reported.
