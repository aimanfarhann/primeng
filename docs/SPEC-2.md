# Ecommerce Platform: SPEC-2 — Refunds, Real Payments, Production

This extends the completed SPEC.md build (Phases 0–7, all gates passed). Same rules of engagement as SPEC.md: read before writing, you decide details, record calls in DECISIONS.md, fix your own errors, phase gates are hard, update PROGRESS.md, commit per phase.

Scope note: SPEC-2 covers refunds and real payments only. Storefront/ops features follow in SPEC-3, and production deployment is deliberately deferred to a later spec. Do not build deployment artifacts (prod profile, nginx, prod compose, CI) in this spec.

Save as `docs/SPEC-2.md` and start with:
`Read docs/SPEC-2.md and execute it, starting at Phase 8. Follow the rules of engagement from docs/SPEC.md exactly.`

---

## Phase 8: Refund and restock

Decision, made: money and goods are separate events. A refund never restocks automatically. The admin chooses per refund.

* Extend `POST /api/admin/orders/{orderNumber}/refund` to accept `{ "restock": boolean, "reason": string }`.
* When `restock` is true and the order previously hit `DEDUCT`: in the same transaction as the status transition, write a `RETURN` stock movement per order item and increase `quantityOnHand` accordingly. The enum value already exists with zero callers; this is its seam.
* When `restock` is false: exactly today's behaviour.
* Restock quantity is the ordered quantity per line. Partial-line restock is out of scope.
* Guard: `RETURN` may only be written for an order whose payment reached `PAID` (i.e., stock was actually deducted). Refunding via any path that never deducted must not restock regardless of the flag. Test this.
* Admin UI: the refund dialog gains a "Return items to inventory" checkbox (default off) and a reason field.
* Tests: (a) refund with restock=true puts on-hand back exactly once and writes RETURN movements; (b) refund with restock=false leaves stock untouched; (c) replaying the refund request (idempotency) does not double-restock.

**Gate:** all three tests green. In the UI: refund an order with the box ticked, verify on-hand recovers in the admin inventory table and the movement appears in the audit trail; refund another with it unticked, verify stock unchanged.

---

## Phase 9: Billplz sandbox

Make `BillplzPaymentProvider` real against the Billplz sandbox (`https://www.billplz-sandbox.com/api`). The `PaymentProvider` interface and webhook pipeline from SPEC.md §5.6 are the contract; do not restructure them.

* Implement `createIntent` via Billplz Bills API (v3): create a collection once (config or lazy-create, record the choice), then a bill per payment intent with amount in sen (integer), the customer email, `callback_url` pointing at `/api/webhooks/payment/billplz`, and `redirect_url` at the frontend payment-result page. The bill's URL is the hosted payment page.
* Webhook: verify Billplz X-Signature (HMAC-SHA256 over the concatenated sorted payload per their spec) before anything else. Then the existing pipeline unchanged: persist raw event, dedupe on provider event id (use the bill id + state), map paid→PAID flow, always 200 on accepted.
* Redirect handler stays read-only, exactly as the mock's does.
* `refund`: Billplz has no refund API in sandbox v3 — implement as a recorded manual refund: mark the payment REFUNDED locally, write the gateway reference as "MANUAL", and surface in the admin UI that the money movement must be done in the Billplz dashboard. Record this limitation in DECISIONS.md and the README.
* Config: `app.payment.provider=billplz` selects it; `BILLPLZ_API_KEY`, `BILLPLZ_COLLECTION_ID` (optional), `BILLPLZ_X_SIGNATURE_KEY`, `BILLPLZ_SANDBOX=true` from environment. Absent credentials with provider=billplz fails fast at startup with a message naming the missing variable. Provider=mock must keep working untouched — it remains the default and the test path.
* Amounts: Billplz wants integer sen. Convert from BigDecimal RM at the provider boundary only; assert round-trip in a unit test (RM 98.09 → 9809 → RM 98.09).
* Tests: signature verification (valid passes, tampered 401), sen conversion, fail-fast on missing config. Live sandbox calls are NOT in the test suite; instead write `docs/billplz-sandbox-checklist.md` with the manual steps to verify one real sandbox payment end to end.
* Do not log the API key. Mask it in any startup config dump.

**Gate:** suite green with provider=mock (no regression). With provider=billplz and dummy credentials, startup fails fast naming the variable. With real sandbox credentials present (I will supply them via .env when I have them), the checklist document describes exactly how to verify a live sandbox payment; if credentials are already present when you reach this gate, execute the checklist yourself and record the result in PROGRESS.md.

---

## Definition of done for SPEC-2

1. Phase 8 and Phase 9 gates passed, committed per phase.
2. `./mvnw verify` and `ng build --configuration production` green; coverage gate still enforced and met.
3. Mock provider remains the default and fully working; Billplz is a config flip plus credentials.
4. `.env.example`, README, DECISIONS.md, PROGRESS.md current; `docs/billplz-sandbox-checklist.md` exists.
5. No secrets or keys committed anywhere, including in docs.
