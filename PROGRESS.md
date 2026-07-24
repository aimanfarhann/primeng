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

---

## Phase 1 — Foundation gaps ✅

**Built**
- **docker-compose**: added MailHog (SMTP 1025, UI 8025) alongside Postgres; postgres init dir mounts `docker/postgres/init/01-create-test-db.sql` (creates `sakai_test` on fresh volumes).
- **springdoc-openapi 2.8.6** (verified working on Boot 4.1/Spring 7): Swagger UI at `/swagger-ui.html`, docs at `/v3/api-docs`; `OpenApiConfig` adds a bearer-JWT scheme (Authorize button). Security permits the swagger paths.
- **MapStruct 1.6.3** dependency + compiler `annotationProcessorPaths` (mappers written from Phase 3).
- **Testcontainers** (BOM 1.21.3 imported; Boot 4 doesn't manage it): `AbstractIntegrationTest` hybrid base — Testcontainers Postgres when Docker is compatible, else compose `sakai_test` fallback. Re-enabled `BackendApplicationTests`; added `UserSeedingIntegrationTest`.
- **RFC 7807**: `GlobalExceptionHandler` now returns `ProblemDetail`; deleted `ApiError`; 401 entry point emits `application/problem+json`. `spring.mvc.problemdetails.enabled=true`.
- **Mail**: `spring-boot-starter-mail` + `spring.mail` → MailHog; `management.health.mail.enabled=false`.
- **CORS**: already correct from Phase 0 (allowed origin localhost:4200, credentials). Verified.
- **`dev.sh` + `dev.ps1`** one-command up (infra + backend + frontend). `.env.example` lists all vars.

**Passed (gate)**
- `docker compose up` → postgres (healthy) + mailhog (8025→200).
- `GET /actuator/health` → `UP`.
- Angular serves at 4200 and reaches API (login from :4200 origin → 200 with `Access-Control-Allow-Origin`).
- Swagger UI `/swagger-ui/index.html` → 200; `/v3/api-docs` → 200.
- Integration tests green against **real PostgreSQL**: `BackendApplicationTests` + `UserSeedingIntegrationTest` (2/2, `mvnw test` BUILD SUCCESS).

**Deferred / notes**
- Testcontainers can't handshake with local Docker Engine 29 (docker-java 400s) → documented hybrid fallback (DECISIONS Phase 1). Standard/CI Docker uses Testcontainers directly.
- Frontend 401→refresh-retry interceptor still Phase 2.

**Gotcha**: capture real mvnw exit codes — `./mvnw … | tail` masks failures with tail's exit 0.

**Phase 2 needs**: registration endpoint + UI, `@EnableMethodSecurity` + `@PreAuthorize` on admin routes, refresh-retry interceptor (frontend), password reset via MailHog, login rate limiting, address book CRUD.

---

## Phase 2 — Identity completion ✅

**Built (backend)**
- Flyway `V2__identity.sql`: `addresses` + `password_reset_tokens`.
- Entities: `Address`, `PasswordResetToken` (+ repos). Fixed a latent Phase 0 bug: `UserRepository` was still `JpaRepository<User, Long>` → `UUID`.
- **Registration**: `AuthService.register` (409 on duplicate), `POST /api/auth/register` auto-logs-in (201 + tokens).
- **Login rate limiting**: `LoginAttemptService` (in-memory sliding window, 5/15min) → 429; wired into `/login`.
- **Password reset**: `PasswordResetService` (single-use 30-min token) + `EmailService` (JavaMailSender → MailHog); `POST /forgot-password` (silent), `POST /reset-password`.
- **Address book**: `AddressService` + `AddressController` (`/api/me/addresses` CRUD, owner-scoped, single-default enforcement).
- **Profile**: `MeController` (`GET/PATCH /api/me`).
- **Admin protection**: `@EnableMethodSecurity`; `AdminCustomerController` (`/api/admin/customers`) guarded by `@PreAuthorize("hasRole('ADMIN')")`.
- Domain exceptions (`BadRequest/NotFound/Conflict/RateLimit`) → RFC 7807 handlers.

**Built (frontend)**
- `AuthService`: `register`, `refresh`, `forgotPassword`, `resetPassword`.
- **Refresh-retry interceptor**: 401 → single shared refresh → retry; on failure clears session → login.
- Auth pages: `register`, `forgotpassword`, `resetpassword` + routes; login links to them.

**Passed (gate)**
- `AuthIntegrationTest` (real Postgres) **4/4 green**: register→login→protected(/me)→refresh→logout; admin route blocks customer (403) / allows admin (200); rate-limit after 5 (429); password reset changes credentials.
- Live API checks: register 201, `/me` 200, address POST 201, admin-as-customer 403. Frontend rebuilds clean.

**Deferred**
- Address-book **UI** → customer account area (Phase 7 storefront). Backend CRUD done + reachable now.
- Jackson: Boot 4 ships **Jackson 3** (`tools.jackson`); no `com.fasterxml…ObjectMapper` bean (jjwt pulls Jackson 2 transitively). Tests use a local mapper.

**Phase 3 needs**: catalog entities (Category/Product/ProductVariant/ProductImage) + migration, admin CRUD, public browse/detail with filter+sort+pagination, MapStruct mappers, seed 40 products, storefront UI (DataView + filters), variant picker.

---

## Phase 3 — Catalog ✅

**Built (backend)**
- Flyway `V3__catalog.sql`: categories, products (+ denormalised `min_price`), product_variants (`attributes` **jsonb**), product_images.
- Entities: `Category`, `Product`, `ProductVariant` (JSONB via `@JdbcTypeCode(SqlTypes.JSON)`), `ProductImage`, `ProductStatus`. Reference-by-UUID style (no JPA collections). `CatalogMapper` (**MapStruct**) for entity→DTO.
- `CategoryService` + `ProductService`: admin CRUD for products/variants/images, slug generation, `min_price` recompute, ACTIVE-only public browse.
- Public API: `GET /api/products` (q, categorySlug, minPrice, maxPrice, sort, page/size), `GET /api/products/{slug}`, `GET /api/categories`. Admin: `/api/admin/products` (+ `/variants`, `/images`), `/api/admin/categories`. Public GET permitted in security.
- `CatalogSeeder`: 5 categories, **40 products, 149 variants** on empty catalog.

**Built (frontend)**
- `core/catalog` service + models; `shared/price.pipe.ts` (single MYR `RM 1,234.56` pipe); `core/auth/admin.guard.ts`.
- Storefront (public, minimal chrome): `pages/shop/product-list` (search + category + price + sort + paginator) and `pages/shop/product-detail` (variant picker, gallery, stock/availability).
- Admin: `pages/admin/admin-products` (lazy table + create/edit dialog with variant rows). Routes + menu ("Store" group).

**Passed (gate)**
- `CatalogIntegrationTest` (real Postgres) **2/2**: admin product + 6 variants → storefront-visible; filter/sort/pagination.
- Browser E2E (`scratchpad/e2e-phase3.mjs`) **9/9**: created a product with 6 variants **through the admin UI**, verified in admin table, on storefront search, detail shows 6 colour options, catalogue lists (42), price sort reorders, pagination advances.

**Deferred**
- Image upload is currently by **URL** (`POST /images` JSON). Real multipart upload + magic-byte validation + controller-served files → Phase 7.
- Add-to-cart button on detail is a placeholder confirmation → wired in Phase 4.

**Phase 4 needs**: Cart/CartItem, guest carts (session token), merge-on-login, InventoryItem/StockMovement, 15-min reservation + scheduled release job, optimistic-lock reservation with retry + the 20-thread concurrency test, cart merge test.

---

## Phase 4 — Cart + Inventory ✅

**Built (backend)**
- Flyway `V4__cart_inventory.sql`: carts, cart_items, inventory_items (`chk` non-negative), stock_movements (append-only), stock_reservations.
- Inventory: `InventoryItem` (rich reserve/release/deduct; available = on-hand − reserved), `StockMovement`, `StockReservation`. `InventoryService` — optimistic-lock retry via **self-injected `REQUIRES_NEW`** single-attempt mutations; writes a movement per change. `@EnableScheduling` + `ReservationReleaseJob` (sweeps expired reservations every minute; 15-min TTL).
- Cart: `Cart`/`CartItem` (user or guest session), `CartService` — add/update/remove (stock-clamped), **merge-on-login** (sum + clamp, delete guest cart). `CartController` (`/api/cart`, guest via `X-Cart-Session`, `/merge`). `InventorySeeder` gives every variant 25–100 units.

**Built (frontend)**
- `core/cart` service (guest session token, cart signals) + models; cart page (`/shop/cart`) with qty/remove/subtotal; add-to-cart wired on product detail; cart badge in storefront header; merge-on-login called from login/register.

**Passed (gate)**
- `InventoryConcurrencyTest` — **20 threads racing for 5 units → exactly 5 successes, 15 out-of-stock, reserved=5, on-hand=5, available=0** (zero oversell).
- `CartMergeTest` (2) — merge sums matching variants; clamps to available.
- `ReservationExpiryTest` — expired reservation released, RELEASE movement written.
- Live: guest add-to-cart → cart populated (itemCount, subtotal, availability). Inventory seeded for 161 variants.

**Phase 5 needs**: Coupon/CouponRedemption, ShippingRate, tax; Order/OrderItem/OrderStatusHistory/Payment/PaymentWebhookEvent; totals engine (to the sen); `POST /checkout/session` (reserve) + `POST /orders` (Idempotency-Key); order state machine; MockPaymentProvider (hosted page + HMAC webhook) + BillplzPaymentProvider (fail-fast); webhook idempotency; the 5.1/5.5/5.6/5.8 tests.

---

## Phase 5 — Checkout, Orders, Payment ✅

**Built (backend)**
- Flyway `V5`: coupons, coupon_redemptions, shipping_rates (seeded W/E-MY tiers), orders (jsonb address snapshots), order_items (jsonb attr snapshot), order_status_history, payments, payment_webhook_events, idempotency_keys; seeds coupons WELCOME10/SAVE20.
- **Totals engine** `CheckoutCalculator` (pure, to the sen, HALF_UP); `CouponService` (validate/compute/atomic redeem, 5.7); `ShippingService` (region+weight).
- **Orders**: `Order`/`OrderItem`/`OrderStatusHistory`; `OrderStateMachine` (5.3, only mutator, 409 on illegal); `OrderNumberGenerator` (ORD-YYYYMMDD-NNNN); `CheckoutService.placeOrder` (snapshot prices 5.1, reserve stock 5.2, redeem coupon, totals 5.8, payment intent).
- **Idempotency** (5.5): `IdempotencyService` (hash+store), `Idempotency-Key` on `POST /orders` (replay 200 / different-body 422). Uses Boot 4's Jackson 3 mapper (handles `Instant`).
- **Payments** (5.6): `PaymentProvider` iface; `MockPaymentProvider` (hosted `/mock-gateway/pay/{intentId}`, fires HMAC-signed webhook) default; `BillplzPaymentProvider` fail-fast when creds absent; `PaymentService.processWebhook` verifies signature → persists event → dedups by event id → PAID + deduct stock, else FAILED; webhook returns 401 (bad sig) / 200 (accepted).
- Endpoints: `/api/checkout/{shipping-options,session}`, `POST /api/orders`, `/api/me/orders[/{n}]` (ownership 404, 5.9), `/api/payments/{n}/status`, `/api/webhooks/payment/{provider}`, `/mock-gateway/**`.

**Built (frontend)**
- `core/checkout` service; 1-page checkout (address + region + shipping options + coupon + live summary) → redirect to gateway; order-confirmation page (polls status).

**Passed (gate)**
- `TotalsTest` (4) — 5.8 to the sen (99.99/15.00/5.10/8.00/98.09) + capping.
- `CheckoutIntegrationTest` (6) — order→webhook PAID+deduct-once on **5× replay**; fail leaves stock intact; bad-signature 401; idempotent orders (200/422); price snapshot (5.1); ownership 404 (5.9).
- Full suite **22/22 green**. Browser E2E (`scratchpad/e2e-phase5.mjs`) **6/6**: real purchase login→cart→checkout→mock gateway→PAID confirmation.

**Deferred**: `/checkout/session` previews totals + validates availability; stock is reserved at **order placement** (tied to the durable order) rather than the session — see DECISIONS. Refunds → Phase 6.

**Phase 6 needs**: admin order list/detail + status transitions + refunds; inventory adjust UI; dashboard metrics; coupon admin CRUD.

---

## Phase 6 — Admin & Ops ✅

**Built (backend)**
- **Order admin**: `OrderAdminService` (paged list by status; detail with full history + `allowedTransitions`; `transition` through `OrderStateMachine`; `refund` = call `provider.refund()` **then** mark `Payment` REFUNDED + drive order → REFUNDED together). `AdminOrderController` (`/api/admin/orders` list, `/{orderNumber}` detail, `/{orderNumber}/transition`, `/{orderNumber}/refund`), `@PreAuthorize("hasRole('ADMIN')")`.
- **Coupon admin**: `CouponAdminService` + `AdminCouponController` — full CRUD (`GET/POST/PATCH/DELETE /api/admin/coupons`).
- **Inventory admin**: `InventoryAdminService` (paged rows: sku, product, on-hand, reserved, available; `adjust` via `InventoryService.adjust` → writes a `StockMovement` audit row) + `AdminInventoryController` (`/api/admin/inventory`, `/{variantId}/adjust`).
- **Dashboard metrics**: `AdminDashboardController` (`/api/admin/dashboard/metrics`) — real figures: `totalOrders`, `paidOrders`, `pendingOrders`, `revenue` (BigDecimal sum of PAID), `customers` (count by role), `activeProducts`. Repos extended: `OrderRepository.findByStatus/countByStatus/sumGrandTotalByStatus`, `UserRepository.countByRole`, `ProductRepository.countByStatus`.
- **Removed** the Phase-1 placeholder `GET /api/dashboard/stats` (hardcoded demo values, `double` money) — replaced by the real admin metrics endpoint.

**Built (frontend)**
- `core/admin/{order,coupon,inventory}-admin.service.ts`.
- `pages/admin/admin-orders.ts` — table + detail dialog: transition `p-select` (built from `allowedTransitions`) + Apply; **Refund** button shown only when `allowedTransitions` includes REFUNDED **and** paymentStatus is PAID; `p-timeline` of status history.
- `pages/admin/admin-coupons.ts` — table + create/edit dialog (code/type/value/min-spend/max-discount/usage+per-user limits/active); create/update/delete.
- `pages/admin/admin-inventory.ts` — lazy paged table + inline `±` adjust per row.
- **Global error toast**: `core/http/error.interceptor.ts` surfaces RFC-7807 ProblemDetail on 409/422/5xx/network as a `MessageService` toast; registered in `app.config.ts`, `<p-toast>` in `app.component.ts`.
- Dashboard `StatsWidget` rewired to `/api/admin/dashboard/metrics` (admin-only fetch; RM revenue via `PricePipe`). Routes `admin/orders|coupons|inventory` (`adminGuard`); Store menu updated.

**Passed (gate)**
- `AdminOrderIntegrationTest` (4) — full lifecycle PAID→PROCESSING→SHIPPED→DELIVERED (history ≥6); illegal PAID→DELIVERED → **409**; refund → payment **and** order both REFUNDED; customer → **403**.
- **Live (running server + Postgres)**: admin login → illegal PAID→DELIVERED = **HTTP 409**; valid PAID→PROCESSING = **200**; **refund → order=REFUNDED + payment=REFUNDED** (confirmed via admin detail API *and* direct DB join), `provider.refund()` genuinely invoked (`mock_refund_…` reference); status history persisted (5 rows). `ng build` + backend compile green. Illegal-transition 409 is what the global interceptor turns into an error toast.

**Phase 7 needs**: multipart image upload with magic-byte validation; seed script (clean clone → buyable store); README + `.env.example`; OpenAPI polish; final gate — `./mvnw verify`, `ng build --configuration production`, clean clone + `docker compose up` + seed, 70% coverage on service/domain, every §5 rule tested.

---

## Phase 7 — Hardening ✅

**Built (backend)**
- **Image upload, validated by magic bytes**: `ImageStorageService` accepts a file only if its leading bytes are a real JPEG/PNG/GIF/WebP — a non-image renamed `.jpg` is rejected (422). Size-capped (`app.uploads.max-bytes`, 2 MiB) under a 3 MB multipart transport cap; stored under `app.uploads.dir`, served read-only at `/uploads/**` (`WebConfig`). Endpoint `POST /api/admin/products/{id}/images/upload` (multipart). `MaxUploadSizeExceededException` → 422.
- **Coverage gate**: JaCoCo wired into `verify` — HTML/CSV report + a BUNDLE line-coverage **check ≥70%** over service/domain (controllers, DTOs, config, web glue and seeders excluded). Build fails on regression. Measured **74.7%**.
- **Containerised API**: multi-stage `backend/Dockerfile` + `api` service in compose (DB creds mirror `POSTGRES_*`), so `docker compose up` runs Postgres + MailHog + API, migrates, and seeds.
- **Config hardening**: `APP_CORS_ALLOWED_ORIGINS` and `APP_TAX_RATE` made env-overridable.
- Already in place from earlier phases and re-verified: rate limiting (login), ownership checks (`/api/me/orders` 404), Problem Details everywhere, OpenAPI + JWT bearer scheme.

**Built (tests)** — 26 → **37**
- `ImageUploadValidationTest` (2): non-image bytes renamed `.jpg` → 422; real PNG signature → 201 and attached.
- `CouponServiceTest` (6): activation window, minimum spend, usage + per-user limits, capped discount, atomic redeem — §5.7 in depth.
- `AddressServiceTest` (2) + `CategoryServiceTest` (1): CRUD, ownership scoping, two-level nesting.

**Docs & config**
- `.env.example` lists **every** variable (DB, mail, JWT, URLs, CORS, payments incl. Billplz, uploads, tax). `.env` is gitignored; no secrets tracked.
- `README.md` rewritten for the platform: quick start (`docker compose up`), seeded accounts, mock payments + **Billplz swap**, MailHog, Swagger, testing/coverage.

**Passed (gate + Definition of Done)**
- **`./mvnw verify`** — 37 tests, **0 skipped**, BUILD SUCCESS; JaCoCo "All coverage checks have been met".
- **`ng build --configuration production`** — exit 0 (only the pre-existing Sakai bundle-size warning, no errors).
- **Clean clone → buyable store**: `docker compose down -v && docker compose up -d` → fresh Postgres + API seeds from empty → **40 products, 149 stocked variants (9,454 units), 2 users, coupons WELCOME10/SAVE20**; storefront serves products, admin login 200, Swagger reachable. Full purchase path (cart → checkout → mock gateway → PAID) proven by the Phase 5 E2E.
- **§5 coverage** (audited): 5.1 `orderItemPriceIsSnapshot…`; 5.2 `twentyThreadsRacing…`/`expiredReservations…`/`failedPaymentLeavesStockIntact`; 5.3 `orderMovesThroughFullLifecycle`/`illegalTransitionReturns409`; 5.4 `mergeSums…`/`mergeClamps…`; 5.5 `orderPlacementIsIdempotent`; 5.6 `successWebhookReplayedFiveTimes…`/`badWebhookSignatureIsRejected`; 5.7 `CouponServiceTest`×6 + totals caps; 5.8 `threeItemsAt3333…`/`taxAppliesToSubtotalMinusDiscountOnly…`; 5.9 `anotherUsersOrderReturns404…`/`adminRouteBlocksCustomer…`.

**Status: all 8 phases (0–7) complete; every gate passed.**

---

# SPEC-2 — Refunds, Real Payments

## Phase 8 — Refund and restock ✅

**Built (backend)**
- `POST /api/admin/orders/{orderNumber}/refund` now accepts `{ "restock": boolean, "reason": string }` (body optional; absent = no restock, today's behaviour).
- `InventoryService.restock(variantId, qty, ref, refId, by)` — returns goods to on-hand and writes a `RETURN` movement (the enum's first caller). Declared `@Transactional(MANDATORY)` so it **joins the refund transaction**: money and goods commit together, unlike the `REQUIRES_NEW` reservation mutations.
- `OrderAdminService.refund(...)` restocks the ordered quantity of every line when the flag is set; the reason is threaded into the status-history note.
- Guard: restock only happens after the existing "only a PAID order can be refunded" check — and PAID is exactly when stock was deducted, so a never-deducted order can't reach the restock loop regardless of the flag.

**Built (frontend)**
- Refund button opens a confirmation dialog with a **"Return items to inventory"** checkbox (default off) and a **reason** field; the toast reports whether items were returned.

**Passed (gate)**
- `RefundRestockIntegrationTest` (4): (a) restock=true returns on-hand exactly once + one RETURN movement; (b) restock=false leaves stock untouched, no RETURN; (c) replaying the refund does not double-restock (payment already REFUNDED → rejected); (d) refunding a never-deducted (unpaid) order does not restock (guard). Existing `AdminOrderIntegrationTest` (no-body refund → restock=false) still green.
- **Live (containerized)**: restock refund recovered on-hand 34→36 with a RETURN movement in `stock_movements`; no-restock refund left on-hand at 54 with zero RETURN movements. `ng build` clean.

## Phase 9 — Billplz sandbox ✅

**Built (backend)**
- `BillplzPaymentProvider` implemented against the sandbox Bills API v3: `createIntent` ensures a collection (configured `BILLPLZ_COLLECTION_ID` or lazy-created "Sakai Store"), creates a bill (amount in **sen**, customer email, `callback_url` → `/api/webhooks/payment/billplz`, `redirect_url` → `/shop/order/{n}`, `reference_1` = order number), and returns the bill URL as the hosted page.
- `verifyWebhook` verifies the **X-Signature** (HMAC-SHA256 over params sorted by key, `key+value` joined by `|`) before anything else, then feeds the unchanged pipeline (persist → dedupe on `billId_state` → paid→PAID). `refund` is a recorded **manual** refund (reference `MANUAL`).
- `PaymentWebhookController` now reads the raw body from the input stream so form-encoded (Billplz) and JSON (mock) callbacks both verify against exact bytes.
- Config: `BILLPLZ_API_KEY`, `BILLPLZ_X_SIGNATURE_KEY`, `BILLPLZ_COLLECTION_ID` (optional), `BILLPLZ_SANDBOX`. Fails fast at startup naming the missing variable. API key never logged. **Mock stays the default and the tested path.**

**Docs**: `docs/billplz-sandbox-checklist.md` (live sandbox verification steps); README "Swapping in Billplz" + `.env.example` updated.

**Passed (gate)**
- `BillplzPaymentProviderTest` (6): sen round-trip (RM 98.09 ↔ 9809), signature valid/tampered/missing, fail-fast on missing API key and signature key.
- **No regression with provider=mock**: `CheckoutIntegrationTest` (mock webhook 5×-replay / fail / bad-sig 401) green after the controller's raw-body change.
- **Live fail-fast**: booting with `APP_PAYMENT_PROVIDER=billplz` and blank creds aborts context refresh with `IllegalStateException: app.payment.provider=billplz but BILLPLZ_API_KEY is not set` (exit 1).
- Real sandbox credentials are not present in `.env`, so the live checklist was not executed; the checklist document describes the end-to-end steps for when they are.

---

# SPEC-3 — Storefront & Operations

## Phase 10 — Notifications, shipment tracking, guest lookup ✅

**Built (backend)**
- **Persistent outbox** (`NotificationOutbox`, migration V6, jsonb payload): `NotificationService.enqueue` writes a row in the caller's transaction (MANDATORY) so a queued email commits with its business event — a dead email never rolls back an order. `OutboxDrainJob` (@Scheduled) claims due PENDING rows via an optimistic-lock compare-and-set (concurrency-safe), renders + sends **outside** any transaction (no DB lock during SMTP), then marks SENT / retries with exponential backoff (1→2→4→8 min) / FAILED after 5 attempts.
- **Transactional emails hooked to the state machine**: `OrderStateMachine` publishes an in-transaction `OrderTransitionedEvent`; `OrderEmailListener` maps AWAITING_PAYMENT→placed, PAID→confirmed, SHIPPED→shipped, DELIVERED→delivered, REFUNDED→refunded and enqueues each. Thymeleaf HTML templates (shared fragments) + a plain-text alternative built from the same payload.
- **Shipment tracking**: `carrier` + `trackingNumber` on Order (V6); the admin transition to SHIPPED **requires both** (400 otherwise), set before the transition so the shipped email carries them.
- **Guest order lookup**: `POST /api/orders/lookup` returns the order only when order number AND email match, else 404 (never reveals which was wrong). Rate limited 10/IP/15 min (`OrderLookupRateLimiter`). Public; permitted in SecurityConfig.

**Built (frontend)**: admin transition dialog collects carrier + tracking for SHIPPED (Apply disabled until both present) and shows shipment info; public `/shop/track` "Track my order" page; carrier/tracking on `OrderResponse`. Guest confirmation email carries the `/shop/track?order=…` link.

**Passed (gate)**
- Integration: `NotificationOutboxIntegrationTest` (send fails → PENDING + backoff + attempt counted → later attempt SENT); `GuestOrderLookupIntegrationTest` (match→200, wrong email→404, wrong order→404). `AdminOrderIntegrationTest` updated for SHIPPED-with-tracking. Suite 51 green, coverage met.
- **Live (containerized + MailHog)**: placing+paying produced **Order received** + **Payment received** emails with correct totals; shipping (carrier+tracking) produced **has shipped** email containing tracking `PL987654321MY`. **MailHog killed mid-flow**: order still committed PAID, both outbox rows PENDING (attempts=1, "Mail server connection failed."); MailHog restored → drain delivered both (SENT) and they landed in MailHog.

## Phase 11 — Reviews and ratings ✅

**Built (backend)**
- `Review` (migration V7, unique `(product_id, user_id)`); rating aggregates `rating_average`/`rating_count` on products. `ReviewService`: verified-purchaser gate (DELIVERED order, or PAID order placed > 14 days ago — native `exists` join orders→items→variants), one-per-product (409), moderation (approve/reject), and **transactional** aggregate recompute on approve/reject/edit/delete. Edit resets the review to PENDING.
- `ReviewController` — public reads (`GET /api/products/{id}/reviews` approved, newest first; `/reviews/summary` average+count+breakdown); authenticated writes (create, edit/delete own, `GET /api/me/reviews`). `AdminReviewController` — list by status, approve/reject. Rating exposed on ProductSummary/ProductDetail; **"Top rated"** sort via the existing Pageable browse.

**Built (frontend)**: `StarRating` on product cards + detail; product-detail **Ratings & reviews** section (average, breakdown bars, write-review form with Verified-purchase badge, approved list); "Top rated" sort option; admin **Review moderation** page (approve/reject) + route + menu.

**Passed (gate)**
- `ReviewIntegrationTest` (3): non-purchaser → **403**; duplicate → **409**; aggregates track approve (count 1 / avg 4.0) → edit (count 0, back to PENDING) → re-approve (count 1 / avg 2.0) → delete (count 0). Suite 54 green, coverage met. Frontend `ng build` clean.

## Phase 12 — Recovery (abandoned cart, back-in-stock, wishlist) ✅

**Built (backend)** — migration V8
- **Abandoned cart**: `AbandonedCartJob` (@Scheduled) reminds ACTIVE carts owned by a known user, idle beyond `app.recovery.cart-idle-hours` (default 24), not yet reminded — one email, then `reminderSentAt` set via optimistic-lock CAS. Converted carts are excluded by status.
- **Back-in-stock**: `StockAlert` (unique `(variant, email)`, guest-friendly). `InventoryService` publishes an in-transaction `StockReplenishedEvent` when available crosses **0 → positive** (receive/adjust/restock/release); `StockAlertListener` enqueues a BACK_IN_STOCK email per WAITING alert (via the outbox) and marks it SENT — once, ever. Public `POST /api/variants/{id}/stock-alerts`.
- **Wishlist**: `WishlistItem` (unique `(user, variant)`); `WishlistService` add/remove/list with live price + stock; `/api/me/wishlist`. `VariantResponse` now carries `available`.
- Email templates `back-in-stock` + `abandoned-cart`; the renderer's text builder is now robust to non-order payloads.

**Built (frontend)**: "Notify me when in stock" on out-of-stock variants (guest email or the signed-in user's); wishlist **heart** toggle on product detail; **/shop/wishlist** page (move-to-cart + remove); stars/stock reflected.

**Passed (gate)**
- `AbandonedCartJobTest` (2): idle cart → exactly one reminder across repeated runs; converted cart → none. `BackInStockTest` (1): fires once on 0→positive, not on a later receipt. `WishlistIntegrationTest` (add/list/remove, idempotent). Suite green, coverage met; `ng build` clean.

## Phase 13 — Discovery (search, related, merchandising) ✅

**Built (backend)** — migration V9
- **Full-text search**: denormalised `category_name` (backfilled + maintained) feeds a STORED generated **weighted `tsvector`** (name A, brand B, category C, description D) with a GIN index. `websearch_to_tsquery` ranked results; **pg_trgm** fallback (name + brand similarity) when FTS is empty, plus a "did you mean" suggestion and an autocomplete (top 8, prefix + trigram). The storefront listing uses FTS when a query is present.
- **Related** (same category, in stock, by rating then recency, max 8) and **frequently-bought-together** (order-item co-occurrence, min 2, max 4, falling back to related).
- **Collections**: `Collection` + `CollectionProduct` (ordered membership), admin CRUD, and a fully **server-driven homepage** (hero, featured collections, best sellers = units in PAID+ orders last 30 days, new arrivals) — no hardcoded ids.
- Recently-viewed table scaffolded (client localStorage drives it for now).

**Built (frontend)**: merchandised **Home** at `/shop` (autocomplete search, hero, best sellers, new arrivals, collection rows); listing moved to `/shop/products` (reads `q`/category from the URL); related + bought-together strips on product detail; recently-viewed recorded on view; admin **Collections** page + route + menu.

**Passed (gate)**
- `DiscoveryIntegrationTest` (4): name-match **outranks** description-match; a **misspelled brand** is still found via the trigram fallback; frequently-bought-together surfaces from co-occurrence; an admin-created collection **appears on the homepage** with no code change. Suite 62 green, coverage met; `ng build` clean.
- **Autocomplete latency** measured live against the seeded catalog (10 warm calls): **avg 9.2 ms, max 10.5 ms** — well under the 100 ms budget.

## Phase 14 — Returns (RMA) ✅

**Built (backend)** — migration V10
- `ReturnRequest` / `ReturnRequestItem` / `ReturnStatusHistory` + `ReturnStatus`/`ReturnReason`. `ReturnStateMachine` (REQUESTED→APPROVED→RECEIVED→REFUNDED; REQUESTED→REJECTED; REQUESTED/APPROVED→CANCELLED) — single authority, history, **409 on illegal**.
- `ReturnService`: eligibility (DELIVERED, within `app.returns.window-days` of delivery, qty ≤ ordered, item not already in an open return), request/approve/reject/mark-received/refund/cancel. **Refund** = proportional amount (`ReturnRefundCalculator`) through the payment provider + **per-line restock via the Phase 8 seam** (exactly the returned quantities) + REFUNDED; a double-refund is blocked (only a RECEIVED return is refundable). Emails at request/approve/refund via the outbox. `OrderItemResponse` now exposes the line `id` for the picker.

**Built (frontend)**: customer **/shop/orders** (order history + "request return" dialog with a line/quantity picker + reason + my-returns list with timeline & cancel); admin **Returns** queue + detail dialog (approve / reject / mark-received / refund) + route + menu.

**Passed (gate)**
- `ReturnRefundCalculatorTest` (3): proportional refund **to the sen** — coupon order, partial return of 1 line of 2 → **RM 28.62**; full return refunds goods + tax but not shipping. `ReturnIntegrationTest` (3): full RMA loop restocks **exactly the returned quantity** (one RETURN movement) and blocks the **double-refund (409)**; a non-delivered order → 400; refund before RECEIVED → 409. Suite green, coverage met; `ng build` clean.

## Phase 15 — Store operations ✅

**Built (backend)** — migration V11 (`inventory_items.low_stock_threshold` default 5; `admin_audit_log` table + indexes)
- **Low stock**: `InventoryItem.lowStockThreshold`; `findLowStock()`/`countLowStock()` (available = on_hand − reserved ≤ threshold). `GET /api/admin/inventory/low-stock` (scarcest first) + a `lowStockVariants` count on the dashboard metrics.
- **Sales reports**: `report` package — native per-day aggregations (gross+orders, units, order-level refunds, RMA refunds) merged into a `SalesReport` (gross/refunds/net/orders/units/AOV by day + totals), **top products** and **revenue by category**. `GET /api/admin/reports/sales` (JSON) and `/sales.csv` (hand-rolled CSV, daily table + TOTAL row). Net = paid gross − refunds; a fully refunded order nets to zero.
- **Product CSV import/export**: `catalog.csv` package — `Csv` RFC-4180 codec; `ProductCsvService` (validate → dry-run report / commit) upserting one product+variant per row by SKU; `ProductCsvWriter` applies each row in its own `REQUIRES_NEW` txn (all-or-nothing per product). `POST /api/admin/products/import?dryRun=` (multipart) + `GET /api/admin/products/export.csv`.
- **Invoice PDF**: `InvoiceService` (OpenPDF) renders `INV-{orderNumber}` from the order snapshot. `GET /api/admin/orders/{n}/invoice.pdf` (any order) and `GET /api/me/orders/{n}/invoice.pdf` (own only → 404 otherwise).
- **Admin audit log**: `AuditInterceptor` (HandlerInterceptor over `/api/admin/**`) records every mutation in `afterCompletion` (REQUIRES_NEW); `GET /api/admin/audit-log` (paged, newest first).

**Built (frontend)**: **Reports** page (date range, gross/refunds/net/orders/units/AOV cards, by-day table, top products, revenue by category, low-stock watchlist, CSV download) + route + menu; **Audit Log** page + route + menu; product **Import/Export CSV** on the Products page (dry-run report then explicit commit); **Invoice** download on admin order detail and on the customer's My Orders; dashboard **Low Stock** KPI card.

**Passed (gate)**
- `CsvTest` (4): quoting on comma/quote/newline, embedded-comma + escaped-quote parse, line↔parse round-trip, quoted field spanning newlines. `ProductCsvImportIntegrationTest` (3): **a file with one bad row in dry-run reports it and writes nothing**; commit creates then re-import upserts by SKU (no duplicate); unknown category + duplicate-SKU-in-file reported as errors. `SalesReportIntegrationTest` (2): net = gross − refunds and a **fully refunded order nets to zero** (before/after deltas), CSV has header + TOTAL. `InvoiceIntegrationTest` (1): admin gets `%PDF`, owner gets `%PDF`, another customer **404**. `AdminAuditIntegrationTest` (2): an admin mutation is recorded (admin, POST, 200, entityType); reads are not audited. `LowStockIntegrationTest` (2): scarce variant on the report (healthy excluded); dashboard count rises by one.
- Full suite **82 green (0 failures/0 errors)**; JaCoCo bundle **LINE 0.806 ≥ 0.70**; `ng build` production clean.
- **Live gate** (rebuilt container, real sakai DB): Flyway history shows **V11 "store ops" executed** (`low_stock_threshold` column + `admin_audit_log` table present). `GET /reports/sales` → gross 2728.74 − refunds 1081.30 = **net 1647.44**, AOV 2728.74/6 = **454.79**; `/sales.csv` header + day row match. `/inventory/low-stock` → 1 variant (avail 5 ≤ threshold 5). `/products/export.csv` → 13-col header, 149 rows. **Import dry-run of a 1-bad-row file** → `dryRun=true, ok 2, errors 1` ("price is not a valid number", line 3) and **product_variants unchanged (149→149)**. Invoice: admin → **`%PDF`** (1677 B), another customer → **404**. Audit log records `admin@sakai.dev POST /api/admin/products/import → 200`.

## Phase 16 — SEO groundwork ✅

**Built (backend)**
- `SitemapController` at the domain root (permitted without auth): `GET /sitemap.xml` (from ACTIVE products with `<lastmod>`, active categories, active collections; storefront URLs) and `GET /robots.txt` (allow all, **disallow `/admin` and `/api`**, sitemap pointer).

**Built (frontend)**
- `SeoService` — per-route `<title>`, meta description, OpenGraph tags, a `<link rel="canonical">`, and JSON-LD injection into `<head>`.
- **Product JSON-LD** on product detail (name, image, description, sku, brand, `Offer` price/MYR/availability, `aggregateRating` when present) + canonical `/shop/{slug}`.
- **Site-level JSON-LD static in `index.html`** (Organization + WebSite with SearchAction) so view-source shows a JSON-LD tag on every route.
- Titles/descriptions + canonicals wired on every storefront route.

**Route title / description table**

| Route | Title | Meta description |
|---|---|---|
| `/shop` | Sakai Store — Electronics, Audio & Accessories | Discover best sellers, new arrivals and curated collections at Sakai Store. Fast checkout and easy returns. |
| `/shop/products` | Shop all products — Sakai Store (or `Search: {q}` / `{category}`) | Browse the Sakai Store catalogue. Filter by category and price, sort by rating or price, and search by keyword. |
| `/shop/:slug` | `{product name}` — Sakai Store | product description (≤160 chars) |
| `/shop/cart` | Your cart — Sakai Store | Review the items in your shopping cart and proceed to a secure checkout at Sakai Store. |
| `/shop/checkout` | Checkout — Sakai Store | Enter your shipping details and pay securely to place your Sakai Store order. |
| `/shop/track` | Track your order — Sakai Store | Look up your Sakai Store order status and shipment tracking by order number and email. |
| `/shop/wishlist` | Your wishlist — Sakai Store | The items you saved for later at Sakai Store. Move them to your cart when you are ready. |
| `/shop/orders` | My orders — Sakai Store | View your Sakai Store order history, download invoices and request returns. |

**SSR gap** recorded in DECISIONS.md: the SPA is client-rendered, so per-product JSON-LD/title/canonical are JS-injected; site-level JSON-LD is static in `index.html`. Closing the gap = adopting `@angular/ssr` (server build + render server + SSR-safe `window`/`document`/`localStorage` + hydration), left to the deployment spec.

**Passed (gate)**
- `ng build --configuration production` green. **Live gate** (rebuilt container): built `browser/index.html` contains the `application/ld+json` tag with Organization + WebSite schema (**view-source parity** on every route). `GET /sitemap.xml` → **valid XML** (`urlset` parses) with **40 product `<loc>` = 40 ACTIVE products in the DB** (46 `<url>` total: home + products + categories + collections), each product carrying `<lastmod>`. `GET /robots.txt` → `Disallow: /admin` + `Disallow: /api` + sitemap pointer. Product route sets `<title>`, meta description, canonical `/shop/{slug}`, and injects Product JSON-LD (offer price/MYR/availability, aggregateRating).
