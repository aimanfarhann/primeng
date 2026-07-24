# Ecommerce Platform: Build Spec for Claude Code

**This is not a greenfield build.** A Spring Boot plus Sakai application already exists in this repo with working login, logout, and a dashboard. This spec extends that application into an ecommerce platform. Phase 0 exists to reconcile what is on disk against what follows.

Save this file in the repo as `SPEC.md` and start with:
`Read SPEC.md and execute it, starting at Phase 0. Follow the rules of engagement exactly.`

---

## 0. Rules of engagement

* **Read the existing codebase before you write anything.** Do not assume it matches this spec. Do not assume you remember it correctly from earlier in this session. Open the files and look.
* Where the existing code and this spec conflict, this spec wins, unless changing the existing code would break working behaviour with no benefit. Record every such call in `DECISIONS.md` with your reasoning.
* You decide every implementation detail. Do not ask me questions. If a requirement is ambiguous, pick the most conventional option, write your choice into `DECISIONS.md`, and continue.
* Work through the phases in order. Do not skip ahead.
* Each phase has a gate. You must pass the gate before starting the next phase. If a gate fails, fix it yourself and retry. Do not move on with a failing gate.
* Solve all errors on your own. Read the stack trace, form a hypothesis, fix, re-run. If the same error persists after 3 attempts, change approach entirely rather than retrying the same fix.
* Maintain `PROGRESS.md` at the repo root. After each phase, append what you built, what passed, what you deferred, and what the next phase needs.
* Commit at the end of every phase with a conventional commit message.
* No placeholder code, no `TODO: implement later` in anything that a gate tests. Stubs are allowed only where this spec explicitly says so.
* Do not stop until Phase 7's gate passes.

---

## 1. Goal

A working ecommerce platform with a customer storefront and an admin backoffice. A customer can browse products, add to cart, check out, pay, and see their order. An admin can manage products, stock, and orders. Everything runs locally with one command.

Market context is Malaysia: currency MYR, prices displayed as `RM 1,234.56`, timezone `Asia/Kuala_Lumpur`.

---

## 2. Tech stack (pinned, do not substitute)

**Backend**
* Java 21, Spring Boot 4.1.x, Maven
* Spring Web, Spring Data JPA, Spring Security, Spring Validation
* PostgreSQL 16 as the primary database
* Flyway for schema migrations. Every schema change is a versioned migration. No `ddl-auto: update` outside of scratch work.
* MapStruct for entity to DTO mapping
* springdoc-openapi for Swagger UI at `/swagger-ui.html`
* Testcontainers plus JUnit 5 for integration tests
* JWT auth: short lived access token, long lived refresh token stored as an httpOnly cookie

**Frontend**
* Sakai v21 (`primefaces/sakai-ng`), Angular 21, PrimeNG 21, Tailwind 4
* Standalone components, Angular signals for state, typed reactive forms
* HTTP interceptor for auth token attach and 401 refresh retry
* Route guards for `customer` and `admin` areas

**Infrastructure**
* Docker Compose bringing up PostgreSQL, MailHog (SMTP capture on port 8025), and optionally the API
* A single `make dev` or `./dev.sh` that starts everything

---

## 3. Scope

**In scope**

Storefront: product listing with search, filter, sort and pagination; product detail with variant selection; cart; checkout; order confirmation; customer account with order history and address book; register, login, logout, forgot password.

Admin: dashboard with basic metrics; product and variant CRUD with image upload; category management; inventory adjustment; order list, order detail, and status transitions; coupon management; customer list.

**Explicitly out of scope**

Multi vendor, multi currency, multi warehouse, subscriptions, reviews, wishlists, real shipping carrier APIs, real tax authority integration, internationalisation beyond English.

**Stubbed deliberately**

Shipping rates come from a flat rate table you seed. Tax is a single configurable percentage. Email sends through MailHog. Payment goes through the mock provider described in section 5.6.

---

## 4. Domain model

Use `BigDecimal(19,2)` for all money. Use UUID v7 primary keys. Every table gets `created_at`, `updated_at`, and `version` for optimistic locking.

**Identity**
* `User`: email (unique), passwordHash, role (`CUSTOMER` or `ADMIN`), status, emailVerifiedAt
* `Address`: userId, recipientName, phone, line1, line2, city, state, postcode, country, isDefaultShipping, isDefaultBilling

**Catalog**
* `Category`: name, slug (unique), parentId (self referencing, max 2 levels), sortOrder, active
* `Product`: name, slug (unique), description, categoryId, brand, status (`DRAFT`, `ACTIVE`, `ARCHIVED`), publishedAt
* `ProductVariant`: productId, sku (unique), attributes (JSONB, for example `{"color":"Red","size":"M"}`), price, compareAtPrice (nullable), weightGrams, active
* `ProductImage`: productId, variantId (nullable), url, altText, sortOrder, isPrimary

**Inventory**
* `InventoryItem`: variantId (unique), quantityOnHand, quantityReserved. Available equals onHand minus reserved.
* `StockMovement`: variantId, type (`RECEIPT`, `RESERVE`, `RELEASE`, `DEDUCT`, `ADJUSTMENT`, `RETURN`), quantityDelta, referenceType, referenceId, note, createdBy. This table is append only and is the audit trail for stock.

**Cart**
* `Cart`: userId (nullable), sessionToken (nullable, for guests), status (`ACTIVE`, `CONVERTED`, `ABANDONED`), expiresAt
* `CartItem`: cartId, variantId, quantity, unitPriceSnapshot, addedAt

**Order**
* `Order`: orderNumber (human readable, format `ORD-YYYYMMDD-NNNN`), userId (nullable for guest checkout), customerEmail, status, subtotal, discountTotal, shippingTotal, taxTotal, grandTotal, currency, shippingAddress (embedded snapshot, not a foreign key), billingAddress (embedded snapshot), placedAt, notes
* `OrderItem`: orderId, variantId, skuSnapshot, productNameSnapshot, variantAttributesSnapshot, unitPrice, quantity, lineTotal
* `OrderStatusHistory`: orderId, fromStatus, toStatus, changedBy, reason, createdAt

**Payment**
* `Payment`: orderId, provider, providerPaymentId, method, amount, currency, status (`PENDING`, `AUTHORIZED`, `PAID`, `FAILED`, `REFUNDED`, `PARTIALLY_REFUNDED`), idempotencyKey (unique), rawPayload (JSONB), paidAt
* `PaymentWebhookEvent`: provider, providerEventId (unique), payload, receivedAt, processedAt, processingError. Every inbound webhook is persisted before it is processed.

**Promotions**
* `Coupon`: code (unique, uppercase), type (`PERCENT` or `FIXED`), value, minSubtotal, maxDiscount, startsAt, endsAt, usageLimit, usageCount, perUserLimit, active
* `CouponRedemption`: couponId, orderId, userId, discountApplied

**Shipping and tax**
* `ShippingRate`: name, region (`WEST_MY`, `EAST_MY`), minWeightGrams, maxWeightGrams, price, estimatedDays
* Tax as a config property `app.tax.rate`, applied on subtotal minus discount.

---

## 5. Business rules

These are the rules that matter. Implement them exactly and cover each one with a test.

### 5.1 Price snapshots
`OrderItem` stores sku, product name, variant attributes, and unit price copied at the moment the order is placed. Order totals are never recomputed from the live catalog. Changing a product price must not alter any existing order. Write a test that proves this.

### 5.2 Stock reservation lifecycle
1. On `POST /checkout/session`, reserve stock for every cart line. `quantityReserved` increases, `quantityOnHand` is untouched. Write a `RESERVE` stock movement.
2. Reservation expires after 15 minutes. A scheduled job releases expired reservations and writes a `RELEASE` movement.
3. On payment confirmed, deduct: `quantityOnHand` decreases, `quantityReserved` decreases, write a `DEDUCT` movement.
4. On order cancelled before payment, release immediately.

Reservation must use optimistic locking on `InventoryItem` with retry. Write a concurrency test: 20 threads racing to buy the last 5 units must produce exactly 5 successes and 15 out of stock failures, with zero negative stock.

### 5.3 Order state machine
```
CREATED -> AWAITING_PAYMENT -> PAID -> PROCESSING -> SHIPPED -> DELIVERED
CREATED / AWAITING_PAYMENT   -> CANCELLED
PAID / PROCESSING            -> REFUNDED
AWAITING_PAYMENT             -> PAYMENT_FAILED -> AWAITING_PAYMENT (retry)
```
Any transition not listed above throws `IllegalOrderTransitionException` and returns HTTP 409. Every successful transition writes an `OrderStatusHistory` row. Never mutate `Order.status` outside the state machine service.

### 5.4 Cart merge on login
A guest builds a cart against a `sessionToken`. On login, merge into the user's existing active cart. Same variant in both carts means quantities are summed, then clamped to available stock. Delete the guest cart afterwards. Test this.

### 5.5 Idempotency
`POST /orders` and `POST /payments/intent` require an `Idempotency-Key` header. Store key, request hash, and response. A replay with the same key returns the original response with HTTP 200 and does not create a second order. A different body under the same key returns HTTP 422.

### 5.6 Payments
Define an interface:
```java
public interface PaymentProvider {
    PaymentIntent createIntent(Order order, String idempotencyKey);
    PaymentResult verifyWebhook(String rawBody, Map<String,String> headers);
    RefundResult refund(Payment payment, BigDecimal amount);
    String name();
}
```
Provide two implementations:
* `MockPaymentProvider`, the active default. It exposes a local hosted payment page at `/mock-gateway/pay/{intentId}` with Success, Fail, and Timeout buttons. On Success it fires a real HTTP webhook to your own `/api/webhooks/payment/mock` endpoint with an HMAC signature. This means the full production shaped flow is exercised with no external credentials.
* `BillplzPaymentProvider`, wired against Billplz sandbox and reading `BILLPLZ_API_KEY` and `BILLPLZ_X_SIGNATURE` from environment. Selected by setting `app.payment.provider=billplz`. If credentials are absent it must fail fast at startup with a clear message, not at request time.

Webhook rules, non negotiable:
* The webhook, not the browser redirect, is what moves the order to `PAID`.
* Verify the signature before doing anything else. Reject with HTTP 401 on mismatch.
* Persist the raw event to `PaymentWebhookEvent` before processing.
* Deduplicate on `providerEventId`. A replayed webhook is a no op that still returns HTTP 200.
* Always return HTTP 200 for events you have accepted, even if downstream processing is queued, so the gateway stops retrying.
* The return URL handler only reads current order status and renders it. It never mutates state.

Write a test that posts the same webhook 5 times and asserts the order is paid once and stock is deducted once.

### 5.7 Coupons
Validate at cart level and re-validate at order placement. Check active, date window, min subtotal, global usage limit, and per user limit. Percent discounts are capped at `maxDiscount`. Discount applies to subtotal only, never to shipping. Increment `usageCount` atomically at order placement, not at cart apply.

### 5.8 Totals
```
subtotal      = sum(orderItem.lineTotal)
discountTotal = coupon result, capped at subtotal
taxTotal      = round((subtotal - discountTotal) * app.tax.rate, 2, HALF_UP)
shippingTotal = shipping rate lookup by total weight and region
grandTotal    = subtotal - discountTotal + taxTotal + shippingTotal
```
Compute totals server side only. If the client sends totals, ignore them. Write a test with awkward values (for example three items at RM 33.33 with a 15 percent coupon) and assert every field to the sen.

### 5.9 Security
* BCrypt with strength 12.
* Access token 15 minutes, refresh token 7 days in an httpOnly SameSite=Lax cookie.
* Admin endpoints under `/api/admin/**` require `ROLE_ADMIN`, enforced by `@PreAuthorize`, not by URL matching alone.
* A customer can only read their own orders. Verify ownership in the service layer. Write a test where user A requests user B's order and gets HTTP 404, not 403, so order existence is not leaked.
* Rate limit login at 5 attempts per email per 15 minutes.
* Validate and constrain image uploads: max 5MB, jpg/png/webp only, verify magic bytes not just the extension, store outside the webroot, serve through a controller.

---

## 6. API surface

RESTful, JSON, all responses envelope free. Errors follow RFC 7807 Problem Details. Paginated endpoints accept `page`, `size`, `sort` and return Spring `Page` shape.

**Public**
```
GET    /api/products                  filter: q, categorySlug, minPrice, maxPrice, sort
GET    /api/products/{slug}
GET    /api/categories
POST   /api/auth/register
POST   /api/auth/login
POST   /api/auth/refresh
POST   /api/auth/logout
POST   /api/auth/forgot-password
POST   /api/auth/reset-password
```

**Cart and checkout**
```
GET    /api/cart
POST   /api/cart/items
PATCH  /api/cart/items/{id}
DELETE /api/cart/items/{id}
POST   /api/cart/coupon
DELETE /api/cart/coupon
GET    /api/checkout/shipping-options
POST   /api/checkout/session          reserves stock, returns a checkout summary
POST   /api/orders                    Idempotency-Key required, creates order + payment intent
```

**Customer**
```
GET    /api/me
PATCH  /api/me
GET    /api/me/orders
GET    /api/me/orders/{orderNumber}
GET    /api/me/addresses
POST   /api/me/addresses
PATCH  /api/me/addresses/{id}
DELETE /api/me/addresses/{id}
```

**Payment**
```
POST   /api/payments/intent
POST   /api/webhooks/payment/{provider}      public, signature verified, no auth
GET    /api/payments/{orderNumber}/status
```

**Admin**
```
GET|POST|PATCH|DELETE  /api/admin/products
GET|POST|PATCH|DELETE  /api/admin/products/{id}/variants
POST                   /api/admin/products/{id}/images
GET|POST|PATCH|DELETE  /api/admin/categories
GET                    /api/admin/inventory
POST                   /api/admin/inventory/{variantId}/adjust
GET                    /api/admin/orders
GET                    /api/admin/orders/{orderNumber}
POST                   /api/admin/orders/{orderNumber}/transition
POST                   /api/admin/orders/{orderNumber}/refund
GET|POST|PATCH|DELETE  /api/admin/coupons
GET                    /api/admin/customers
GET                    /api/admin/dashboard/metrics
```

---

## 7. Frontend

Two layouts inside the Sakai shell.

**Storefront** (public, minimal chrome, hide the Sakai sidebar)
Home with featured products, product listing with PrimeNG `DataView` plus filter sidebar, product detail with variant picker and stock badge, slide over cart, three step checkout (address, shipping, payment), order confirmation, account area, login and register.

**Admin** (full Sakai sidebar and topbar)
Dashboard with metric cards and a revenue chart, product table with lazy loaded server side pagination, product editor with a variant matrix builder, inventory table with inline adjust, order table with status filter chips, order detail with a status transition control and a timeline of `OrderStatusHistory`, coupon manager, customer list.

Frontend rules:
* Every list is server side paginated. No fetching all rows and filtering in the browser.
* Optimistic UI for cart quantity changes, with rollback on error.
* Disable the pay button and show a spinner during payment. Guard against double submit on the client as well as the server.
* Every price renders through one shared currency pipe. No inline formatting.
* Loading skeletons for every async view, and a real empty state for every list.
* Global HTTP error interceptor mapping Problem Details to PrimeNG toasts.

---

## 8. Phases and gates

**Phase 0: Audit and align**

Inventory the existing application and reconcile it against this spec before writing any ecommerce code.

1. Write `ARCHITECTURE.md` describing exactly what exists today: every entity with its fields and ID type, every endpoint, the auth mechanism, the database and how the schema gets created, the Angular routes and components, the build and run commands, and what tests exist. Derive this by reading files, not from memory.
2. Produce a conflict table in `DECISIONS.md`: for each area below, what the code does today, what this spec requires, and your resolution.
3. Apply the alignments below. They are cheap now, while the app is small, and expensive once there are fifteen more entities on top.

Alignments to apply:
* PostgreSQL 16 via Docker Compose. If the app uses H2 or any embedded database, migrate it.
* Flyway owns the schema. If `ddl-auto` is `update` or `create`, generate `V1__baseline.sql` from the current schema, then set `ddl-auto: validate`.
* Primary keys are UUID v7. If existing entities use `Long`, migrate them now.
* `User` has `email` (unique), `passwordHash`, `role` as an enum of `CUSTOMER` and `ADMIN`, and `status`. If the model uses `username` or has no role concept, restructure it.
* Auth is a JWT access token plus an httpOnly refresh cookie per section 5.9. If the app uses server sessions, or a single long lived token with no refresh, replace it.
* The `created_at`, `updated_at`, and `version` conventions in section 4 apply to existing entities too.

Preserve rather than rebuild: the Sakai shell and layout config, working routes and guards, the existing login and dashboard screens (extend them, do not regenerate), any working HTTP interceptors.

**Gate:** login, logout, and the dashboard still work end to end against PostgreSQL on a Flyway managed schema. `ARCHITECTURE.md` and the conflict table exist and are accurate. Commit before starting Phase 1.

**Phase 1: Foundation gaps**
Only what Phase 0 found missing: Docker Compose with PostgreSQL and MailHog, CORS, springdoc, MapStruct, Testcontainers, RFC 7807 error handling, the `make dev` entry point.
**Gate:** `docker compose up` succeeds, `GET /actuator/health` returns UP, Angular serves at 4200 and reaches the API, Swagger UI loads, one Testcontainers integration test runs green.

**Phase 2: Identity completion**
Fill the gaps around what already exists: registration, `@PreAuthorize` on admin routes, refresh rotation, password reset through MailHog, login rate limiting, the address book.
**Gate:** register, login, hit a protected endpoint, refresh an expired token, logout. An admin route blocks a customer. All as integration tests, all green.

**Phase 3: Catalog**
Categories, products, variants, images, admin CRUD, public browse and detail, seed 40 realistic products with variants.
**Gate:** create a product with 6 variants through the admin UI, see it on the storefront, filter and sort work, pagination works.

**Phase 4: Cart and inventory**
Cart, cart items, guest carts, merge on login, inventory, reservations, the release job.
**Gate:** the concurrency test from 5.2 passes. The cart merge test passes. Reservation expiry releases stock.

**Phase 5: Checkout, orders, payment**
Coupons, shipping rates, tax, totals, order placement, idempotency, the state machine, mock gateway, webhooks.
**Gate:** end to end test placing an order, paying via the mock gateway success path, webhook flips it to PAID and deducts stock. Fail path leaves stock intact. Webhook replayed 5 times processes once. The totals test passes to the sen.

**Phase 6: Admin operations**
Order management, transitions, refunds, inventory adjustment, dashboard metrics, coupon admin.
**Gate:** move an order through the full lifecycle in the UI. An illegal transition returns 409 and shows an error toast. Refund updates payment status and order status together.

**Phase 7: Hardening**
Rate limiting, upload validation, ownership checks, Problem Details everywhere, OpenAPI complete, seed script, README.
**Gate:** the full test suite passes. A fresh clone plus `docker compose up` plus one seed command yields a browsable, buyable store. README documents how to run it and how to swap in Billplz.

---

## 9. Definition of done

1. `./mvnw verify` passes with no skipped tests.
2. `ng build --configuration production` passes with no errors.
3. From a clean clone: one command up, one command seed, storefront browsable at 4200, admin loginable, a full purchase completable end to end through the mock gateway.
4. Test coverage at or above 70 percent on service and domain packages. Controllers may be lower, entities excluded.
5. Every rule in section 5 has at least one named test asserting it.
6. `PROGRESS.md` and `DECISIONS.md` are complete and current.
7. No secrets committed. `.env.example` lists every required variable.

---

## 10. Guardrails

* Do not invent a different stack. Do not swap PostgreSQL for H2 outside of tests, and do not swap Sakai for a hand rolled UI.
* Do not use `spring.jpa.hibernate.ddl-auto=update`. Flyway owns the schema.
* Do not use `double` or `float` for money anywhere.
* Do not put business logic in controllers. Controllers validate input and delegate.
* Do not let the frontend calculate or send totals.
* Do not trust the payment redirect for state changes.
* Do not disable CSRF wholesale. Exempt only the webhook path, and protect it with signature verification.
* Do not use `@Transactional` on a method that calls an external HTTP API.
* Do not commit generated `node_modules` or `target`.
* Do not mark a phase complete when its gate is failing. Fix it and re-run.
