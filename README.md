# Sakai Ecommerce Platform

A full-stack ecommerce platform: a customer storefront and an admin backoffice.
Customers browse products, add to cart, check out, pay through a mock gateway, and
see their orders; admins manage products, stock, coupons, and the order lifecycle.

Market context is **Malaysia** — currency MYR (`RM 1,234.56`), timezone
`Asia/Kuala_Lumpur`, SST-style tax.

- **Backend** — Java 21, Spring Boot 4.1, Spring Security (JWT), Spring Data JPA,
  PostgreSQL 16, Flyway, MapStruct, springdoc-openapi.
- **Frontend** — Sakai v21 (Angular 21, PrimeNG 21, Tailwind 4), standalone
  components, signals, functional HTTP interceptors, route guards.
- **Infra** — Docker Compose (PostgreSQL + MailHog + API), a mock hosted payment gateway.

---

## Features

**Storefront** — merchandised home (hero, featured collections, best sellers, new
arrivals); product listing with full-text search (typo-tolerant fallback +
autocomplete), filter / sort / pagination; product detail with variant selection,
ratings & reviews, related and frequently-bought-together strips, recently-viewed,
wishlist and back-in-stock alerts; cart (guest + authenticated with merge-on-login);
one-page checkout with coupons and shipping tiers; mock or Billplz-sandbox payment;
order confirmation and guest order tracking; account order history with **invoice PDF
download** and self-service **returns (RMA)**; register / login / logout /
forgot-password. Transactional **email** at order, payment, shipment, delivery,
refund, back-in-stock, abandoned-cart and return events. SEO: per-route titles /
meta / canonical, Product & Organization/WebSite JSON-LD, `sitemap.xml`, `robots.txt`.

**Admin** — dashboard metrics (incl. low-stock); product & variant CRUD with image
upload and **CSV import (dry-run) / export**; category and collection management;
inventory adjustment and **low-stock report**; order list / detail / status
transitions / **refunds with optional restock** / invoice download; **returns**
queue (approve / reject / receive / proportional refund + restock); coupon
management; review moderation; **sales reports** (revenue / orders / units / AOV by
day, top products, revenue by category, CSV export); append-only **admin audit log**.

---

## Architecture

```
Browser ─► Angular (Sakai, :4200) ──HTTP + JWT──► Spring Boot API (:8080) ─► PostgreSQL 16
            • storefront + admin                   • REST + RFC 7807 errors      (Flyway-managed)
            • auth guard + admin guard             • JWT access + refresh cookie
            • HTTP interceptors (Bearer, errors)   • Flyway migrations, seeders
                                                    • mock payment gateway ──webhook──┐
                                                    • SMTP ─► MailHog (:8025)          │
                                                    └───────────────────────────────◄─┘ (HMAC-signed)
```

- **Stateless JWT** — HS256 access token (15 min) in memory; a long-lived refresh
  token in an httpOnly cookie. The SPA attaches the Bearer token and transparently
  refreshes on 401.
- **Payments never trust the redirect** — the order flips to PAID only when the
  gateway posts an HMAC-signed webhook, which is verified and processed exactly once.
- **Flyway owns the schema** — every change is a versioned migration; Hibernate only
  validates.

---

## Prerequisites

- **JDK 21** (`JAVA_HOME` set) — a Maven wrapper (`mvnw`) is included.
- **Node 20+** and npm.
- **Docker** + Docker Compose (for PostgreSQL, MailHog, and the API image).

---

## Quick start

```bash
# 1. Configure (safe local defaults; never commit the real .env)
cp .env.example .env

# 2. Bring up infrastructure + API (Flyway migrates, seeders populate a catalog)
docker compose up -d           # PostgreSQL :5432, MailHog :1025/:8025, API :8080

# 3. Start the storefront
cd sakai-ng
npm install
npm start                      # http://localhost:4200
```

Open <http://localhost:4200>. The catalog is **seeded automatically on the API's
first boot** — seeding is idempotent (it no-ops when data already exists), so
`docker compose up` alone yields a browsable, buyable store. To reseed from a clean
slate: `docker compose down -v && docker compose up -d`.

### Seeded accounts

| Role     | Email               | Password   |
|----------|---------------------|------------|
| Admin    | `admin@sakai.dev`   | `admin123` |
| Customer | `user@sakai.dev`    | `user123`  |

Seeded data: ~40 products across 5 categories, each variant stocked, plus demo
coupons `WELCOME10` and `SAVE20`.

### Local development (API on the host, with hot reload)

Prefer running the API directly instead of in a container? Bring up only the
infrastructure and run the backend on the host:

```bash
docker compose up -d postgres mailhog
./dev.sh            # or: cd backend && ./mvnw spring-boot:run   (Windows: ./dev.ps1)
```

---

## Payments

The default provider is a **mock hosted gateway**. At checkout the API creates a
payment intent and redirects the browser to `/mock-gateway/pay/{intentId}`, a local
page with **Pay / Fail / Timeout** buttons. Pay/Fail fire a real HMAC-signed webhook
to `/api/webhooks/payment/mock`; the API verifies the signature, processes it once,
flips the order to PAID (or PAYMENT_FAILED), and deducts stock on success. Timeout
fires nothing, simulating a dropped gateway (the release job frees the reservation).

### Swapping in Billplz

The payment provider is an interface (`PaymentProvider`) selected at startup by
`app.payment.provider`. To use Billplz (sandbox) instead of the mock:

1. Set the provider and credentials in `.env`:
   ```dotenv
   APP_PAYMENT_PROVIDER=billplz
   BILLPLZ_SANDBOX=true
   BILLPLZ_API_KEY=your_sandbox_secret_key
   BILLPLZ_X_SIGNATURE_KEY=your_x_signature_key
   # BILLPLZ_COLLECTION_ID=optional; lazily created if omitted
   ```
2. Restart the API. `BillplzPaymentProvider` is now wired in; it **fails fast at
   startup, naming the missing variable**, if a credential is blank — a
   misconfiguration never reaches a customer at request time. The API key is never
   logged.

`createIntent` creates a Billplz bill (amount in sen) and redirects the shopper to
its hosted page; the callback flips the order to PAID through the same webhook
pipeline as the mock. **Refunds are manual**: Billplz sandbox v3 has no refund API,
so a refund marks the payment/order REFUNDED locally with reference `MANUAL` — you
must complete the money movement in the Billplz dashboard. No other code changes are
required; checkout, the webhook endpoint, and the order state machine are
provider-agnostic. See [docs/billplz-sandbox-checklist.md](docs/billplz-sandbox-checklist.md)
to verify a live sandbox payment end to end.

---

## Email

All outbound mail (password reset, etc.) is captured by **MailHog** — inspect it at
<http://localhost:8025>. Nothing leaves your machine.

## API documentation

Swagger UI: <http://localhost:8080/swagger-ui.html> · OpenAPI JSON:
<http://localhost:8080/v3/api-docs>.

---

## Testing & coverage

```bash
cd backend
./mvnw verify        # all tests against a real PostgreSQL; enforces coverage
```

Integration tests use **Testcontainers** (a throwaway PostgreSQL 16), falling back to
the compose-managed `sakai_test` database when the Docker API is unreachable — never
H2. `verify` also generates a JaCoCo report (`backend/target/site/jacoco/index.html`)
and **fails the build if service/domain line coverage drops below 70%**.

Frontend production build:

```bash
cd sakai-ng
npm run build        # ng build --configuration production
```

---

## Configuration

Every variable is documented in [.env.example](.env.example) with a safe local
default. Notable ones: `APP_JWT_SECRET`, `APP_PAYMENT_PROVIDER`,
`MOCK_WEBHOOK_SECRET`, `BILLPLZ_*`, `APP_TAX_RATE`, `APP_UPLOADS_*`, and the
`DB_*` / `POSTGRES_*` / `MAIL_*` groups. Override them for any non-local deployment.

## Project layout

```
primeNG/
├── backend/          Spring Boot API (Maven) — Dockerfile builds the API image
├── sakai-ng/         Angular storefront + admin (Sakai template)
├── docker/           Postgres init scripts (creates the sakai_test database)
├── docker-compose.yml
├── .env.example
├── SPEC.md           the build specification
├── PROGRESS.md       phase-by-phase status
└── DECISIONS.md      architectural decisions and trade-offs
```

## Documentation

- [SPEC.md](SPEC.md) — the platform specification and business rules (§5).
- [PROGRESS.md](PROGRESS.md) — what was built per phase and how each gate was met.
- [DECISIONS.md](DECISIONS.md) — decisions, trade-offs, and where the spec won conflicts.
