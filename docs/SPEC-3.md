# Ecommerce Platform: SPEC-3 — Storefront and Operations Features

Runs after SPEC-2 (Phases 8–9) is complete. Same rules of engagement as SPEC.md: read the codebase before writing, you decide implementation details, record every judgment call in DECISIONS.md, fix your own errors, phase gates are hard, update PROGRESS.md after each phase, commit per phase with conventional commits.

Production deployment remains out of scope; it comes in a later spec. Everything here must work in the existing dev stack (Docker Compose + MailHog + mock payment provider).

Save as `docs/SPEC-3.md` and start with:
`Read docs/SPEC-3.md and execute it, starting at Phase 10. Follow the rules of engagement from docs/SPEC.md exactly.`

---

## Phase 10: Notification infrastructure and post-purchase basics

Everything later in this spec that sends email builds on this phase. Build it once, properly.

**Email infrastructure**
* HTML email templates via Thymeleaf (or equivalent), one shared base layout (store name, footer), plain-text alternative part for every message.
* Sending is asynchronous and never blocks or fails a business transaction: implement a persistent outbox — `NotificationOutbox` (type, recipient, payload JSONB, status PENDING/SENT/FAILED, attempts, nextAttemptAt) written in the same transaction as the triggering event, drained by a scheduled job with exponential backoff, max 5 attempts, then FAILED with the error recorded. A dead email must never roll back an order.
* All mail goes to MailHog in dev, as today.

**Transactional emails** (each its own template, triggered by the order state machine — hook the transitions, do not scatter send calls through services)
* Order placed (order summary, line items, totals, payment instructions if AWAITING_PAYMENT)
* Payment confirmed
* Order shipped — includes carrier and tracking number
* Order delivered
* Order refunded (states whether items were returned to inventory is NOT included; customer-facing copy only confirms the refund amount)

**Shipment tracking**
* Add `carrier` and `trackingNumber` (both nullable strings) to Order. The admin transition to SHIPPED requires both; the transition endpoint accepts them and the admin UI transition dialog collects them. They appear on the customer order detail page and in the shipped email.

**Guest order lookup**
* `POST /api/orders/lookup` with `{orderNumber, email}` returns the order detail only when both match; otherwise 404 (never reveal which field was wrong). Rate limit 10 attempts per IP per 15 minutes. Public storefront page "Track my order" for it. Guest checkout confirmation email includes the lookup link.

**Gate:** placing and paying an order in the UI produces the placed and paid emails in MailHog with correct totals; shipping it via admin (with carrier + tracking) produces the shipped email containing the tracking number; killing MailHog mid-flow leaves the order transaction intact and the outbox row PENDING, and restoring MailHog delivers it on the next drain. Integration tests cover the outbox retry path and the lookup endpoint's 404-on-mismatch.

---

## Phase 11: Reviews and ratings

* `Review`: productId, userId, orderId, rating 1–5, title, body, status (PENDING, APPROVED, REJECTED), createdAt. Unique constraint (productId, userId).
* Only verified purchasers can review: the user must have an order containing that product in status DELIVERED (or PAID and older than 14 days — record the exact rule you implement in DECISIONS.md). Every review therefore carries a "Verified purchase" badge implicitly; render it anyway.
* Moderation: reviews land PENDING; admin list with approve/reject; only APPROVED reviews are public. Rejected reviews are visible to their author with status shown.
* Aggregates: maintain `ratingAverage` and `ratingCount` on Product, updated transactionally on approve/reject (not computed per page view). Show stars + count on product cards and the product detail page; review list paginated on detail, newest first, with a rating breakdown bar (5★ x%, 4★ y%...).
* Sorting products by rating becomes a storefront sort option.
* Author can edit or delete their own review; edit resets it to PENDING.
* Tests: non-purchaser blocked (403), duplicate review blocked (409), aggregate correctness after approve → edit → re-approve → delete.

**Gate:** end to end in the UI: buy a product, mark delivered, leave a review, approve it in admin, see stars and count update on the listing. All named tests green.

---

## Phase 12: Recovery — abandoned carts, back-in-stock, wishlist

**Abandoned cart email**
* Scheduled job: ACTIVE carts belonging to a known user (guests have no email; skip them), idle for more than 24h, not already reminded → send one reminder email listing the cart contents with a link back to the cart. Exactly one reminder per cart per abandonment (flag on Cart: `reminderSentAt`). If the cart converts, never remind. Test: idle cart gets exactly one email across multiple job runs; converted cart gets none.

**Back-in-stock notifications**
* "Notify me" button on out-of-stock variants (available == 0). `StockAlert`: variantId, email (works for guests too — email field shown if not logged in), status (WAITING, SENT), unique (variantId, email).
* When a stock movement takes a variant's available from 0 to >0, queue notification emails for all WAITING alerts on that variant and mark them SENT. Fire once per alert, ever; re-subscribing after purchase is a new alert. Hook the inventory service, not a poller.
* Test: alert fires exactly once when stock recovers, not again on subsequent receipts.

**Wishlist**
* Per-user wishlist (single list, no named lists). Add/remove from product cards and detail; wishlist page shows current price and stock status; "move to cart" per line. Heart-icon state reflected across the storefront for logged-in users.
* If a wishlisted variant is out of stock, surface the back-in-stock subscribe inline.

**Gate:** abandoned-cart and back-in-stock tests green; in the UI, wishlist add/remove/move-to-cart works and survives logout/login; an out-of-stock product page shows Notify Me, and an admin stock receipt triggers the email in MailHog.

---

## Phase 13: Discovery — search, related products, merchandising

**Search**
* Postgres full-text search over product name, brand, description, and category name: generated tsvector column with weights (name A, brand B, category C, description D), GIN index, `websearch_to_tsquery`, ranked results. Prefix matching for the autocomplete case. No external search engine in this spec.
* Typo tolerance via `pg_trgm` similarity fallback when full-text returns nothing.
* Autocomplete endpoint returning top 8 name matches, debounced search box in the storefront header, full results page reusing the existing listing (filters and sort still apply on top of search results).
* Searches with zero results render a helpful empty state with the trgm "did you mean" suggestion when one exists.

**Related products**
* Product detail shows "You may also like": same category, excluding self, in stock, ordered by rating then recency, max 8. Precomputed queries are fine; no ML.
* "Frequently bought together": products co-occurring in past orders with this one, min co-occurrence 2, max 4 items; fall back to related when none.

**Recently viewed**
* Last 10 viewed products, stored client-side (localStorage is not available in artifacts but this is your Angular app, not an artifact — use localStorage) for guests and merged to server-side per-user storage on login. Strip on the storefront home and product detail.

**Merchandising**
* `Collection`: name, slug, description, heroImage, sortOrder, active, manual product membership (join table with position). Admin CRUD with a product picker.
* Homepage becomes: hero (first active collection), featured collections rows, best sellers (by units in PAID+ orders, last 30 days), new arrivals. All server-driven; no hardcoded product ids.

**Gate:** searching a misspelled brand still finds it; autocomplete responds under 100ms against the seed catalog (measure and record); related and bought-together render on detail with fallbacks working; an admin-created collection appears on the homepage without a code change. Tests cover ranking (name match outranks description match), trgm fallback, and the co-occurrence query.

---

## Phase 14: Returns (RMA)

Builds directly on Phase 8's refund+restock seam. This is the customer-initiated path.

* `ReturnRequest`: orderId, status (REQUESTED, APPROVED, REJECTED, RECEIVED, REFUNDED, CANCELLED), reason (enum: DAMAGED, WRONG_ITEM, NOT_AS_DESCRIBED, CHANGED_MIND, OTHER), customerNote, adminNote, requestedAt; `ReturnRequestItem`: returnRequestId, orderItemId, quantity (≤ ordered quantity).
* Eligibility: order status DELIVERED, within 14 days of delivery (configurable `app.returns.window-days`), items not already in another non-rejected return. Enforce server-side; test each rule.
* State machine, same discipline as orders: REQUESTED → APPROVED → RECEIVED → REFUNDED; REQUESTED → REJECTED; REQUESTED/APPROVED → CANCELLED (by customer). Illegal transitions 409. History table.
* On RECEIVED → REFUNDED (admin action): compute the refund amount as the sum of returned lines' `lineTotal` share, proportionally including their share of any order-level discount, excluding shipping (record this rule in DECISIONS.md); execute through the existing refund path with restock=true for the returned quantities only. Partial-quantity restock is therefore now in scope at the return level — extend the Phase 8 seam to accept per-line quantities rather than whole-order.
* Emails (via Phase 10 outbox): return requested (to customer), approved with return instructions, refund completed.
* Storefront: "Request return" on eligible delivered orders, line/quantity picker, reason, status timeline on the order page. Admin: return queue with filters, detail with approve/reject/mark-received/refund actions.
* Tests: eligibility rules, illegal transitions, proportional refund math to the sen (order with a coupon, partial return of one line of two), restock lands with a RETURN movement for exactly the returned quantity, double-refund of the same return blocked.

**Gate:** full loop in the UI: deliver an order, request a return for one of two lines, approve, receive, refund; verify the refund amount matches the proportional math, stock recovers by exactly the returned quantity, and all three emails hit MailHog. All named tests green.

---

## Phase 15: Store operations

* **Low-stock alerts**: `lowStockThreshold` on InventoryItem (default from config). Dashboard card listing variants at or under threshold; badge count in the admin sidebar.
* **Sales reports**: admin reports page — revenue, order count, units, AOV over a selectable range, grouped by day; top products; revenue by category. Server-aggregated queries, charted with the existing chart stack, CSV export of each report. Revenue counts orders that reached PAID, minus refunds, in MYR.
* **Product CSV import/export**: export the full catalog (products + variants, one row per variant) to CSV; import the same shape — upsert by SKU, validate everything, dry-run mode returning a per-row error report before anything is written, all-or-nothing apply within a transaction per product. Images stay URL-based in CSV. Test: import of a file with one bad row in dry-run reports it and writes nothing.
* **Invoice PDF**: per-order PDF (store details, billing/shipping snapshots, line items, totals, payment reference) generated server-side, downloadable from admin order detail and customer order history. Number it `INV-` + orderNumber.
* **Admin audit log**: append-only `AdminAuditLog` (adminUserId, action, entityType, entityId, before/after JSONB where cheap, ip, createdAt) written from a focused aspect/interceptor over admin mutating endpoints. Admin-viewable, filterable by user and entity. You have done this pattern before at production scale; keep it lean.

**Gate:** dashboard shows a live low-stock list after adjusting a variant below threshold; a report over the seeded+test data exports a CSV whose totals reconcile with the orders table (verify with a SQL cross-check recorded in PROGRESS.md); CSV round-trip export→import of the catalog is a no-op; invoice PDF renders correct totals for an order with a coupon; every admin mutation in a manual click-through session appears in the audit log.

---

## Phase 16: SEO groundwork

Deployment comes later, but the storefront should stop being invisible to crawlers the day it ships. Only the non-structural pieces now.

* Angular Meta/Title services: unique title and meta description per storefront route; product pages get product name, price, availability.
* JSON-LD structured data on product pages (Product schema: name, image, description, sku, offers with price/currency/availability, aggregateRating when present) and on the org level (Organization, WebSite with SearchAction).
* `GET /sitemap.xml` generated by the backend from active products, categories, and collections; `robots.txt` allowing the storefront and disallowing `/admin` and `/api`.
* Canonical URLs on product/category/collection pages.
* Record in DECISIONS.md, for the deployment spec to pick up: SSR via `@angular/ssr` is the known structural gap for crawlability of a client-rendered SPA; note what adopting it would touch, do not implement it now.

**Gate:** view-source of a product route in the dev server shows the JSON-LD script tag; sitemap.xml validates and contains every ACTIVE product; a route-by-route table of titles/descriptions is in PROGRESS.md.

---

## Explicitly out of scope for SPEC-3

Loyalty/points, gift cards, live chat, multi-currency, multi-vendor, BNPL, SSR, real search engines (Elasticsearch/Meilisearch), shipping carrier API integration, and anything requiring third-party accounts beyond what already exists. If a feature here seems to need one, stub it the way SPEC.md §5.6 stubbed payments and record it.

## Definition of done for SPEC-3

1. All Phase 10–16 gates passed, committed per phase.
2. `./mvnw verify` and `ng build --configuration production` green; coverage gate still enforced and met on the enlarged codebase.
3. Every scheduled job (outbox drain, cart reminder, reservation release) is idempotent and safe to run concurrently with itself; state this per job in DECISIONS.md with the mechanism.
4. Flyway migrations only; no `ddl-auto` changes.
5. `.env.example`, README, DECISIONS.md, PROGRESS.md current. README's feature list updated to match reality.
6. No secrets committed.
