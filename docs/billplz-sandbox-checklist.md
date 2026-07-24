# Billplz sandbox — manual verification checklist

Live sandbox calls are **not** in the automated test suite (they need real
credentials and a publicly reachable callback URL). This is the manual procedure
to verify one real sandbox payment end to end. The mock provider remains the
default and the tested path; Billplz is a config flip plus credentials.

> Never commit real keys. Put them in `.env` (gitignored), not in code or docs.

## 1. Get sandbox credentials

1. Create a **sandbox** account at <https://www.billplz-sandbox.com>.
2. Settings → **API keys**: copy your **Secret Key** → `BILLPLZ_API_KEY`.
3. Account settings → **X Signature Key**: copy it → `BILLPLZ_X_SIGNATURE_KEY`.
4. (Optional) Create a Collection and copy its id → `BILLPLZ_COLLECTION_ID`.
   If you skip this, the app lazily creates a collection named "Sakai Store" on
   the first payment and reuses it for the process lifetime.

## 2. Make the callback reachable

Billplz's server must POST the callback to `/api/webhooks/payment/billplz`, so
`localhost` is not reachable from Billplz. Expose the backend with a tunnel:

```bash
# example with cloudflared or ngrok — any HTTPS tunnel to localhost:8080 works
cloudflared tunnel --url http://localhost:8080     # -> https://<random>.trycloudflare.com
```

Set `APP_BACKEND_BASE_URL` to the tunnel URL so the bill's `callback_url` points
back to your machine.

## 3. Configure `.env`

```dotenv
APP_PAYMENT_PROVIDER=billplz
BILLPLZ_SANDBOX=true
BILLPLZ_API_KEY=<your sandbox secret key>
BILLPLZ_X_SIGNATURE_KEY=<your X signature key>
# BILLPLZ_COLLECTION_ID=<optional>
APP_BACKEND_BASE_URL=https://<your-tunnel-host>
```

Restart the backend. Confirm the log line `Billplz provider active (sandbox=true, …)`
and that **the API key is never printed**. With a missing key the app fails fast
at startup naming the variable.

## 4. Pay one order

1. In the storefront, add an item to the cart and check out.
2. You are redirected to the **Billplz sandbox hosted bill page** (the bill `url`).
3. Complete the sandbox payment (Billplz sandbox lets you flip the bill to paid).

## 5. Verify the result

- [ ] Billplz POSTs the callback; the backend logs **no 401** for
      `/api/webhooks/payment/billplz` (signature verified).
- [ ] The order moves to **PAID** (admin order detail, or `GET /api/payments/{orderNumber}/status`).
- [ ] Stock was **deducted once** for the ordered quantity (admin inventory / a
      `DEDUCT` movement in `stock_movements`).
- [ ] The browser redirect lands on `/shop/order/{orderNumber}` showing the order.
- [ ] A replayed callback (same bill id + state) is a **no-op** (already-processed
      event; status unchanged).

## 6. Refund (manual)

Billplz sandbox v3 has **no refund API**. In this app:

- [ ] Admin → order → **Refund** marks the payment and order **REFUNDED** locally
      with gateway reference **`MANUAL`**.
- [ ] The actual money movement must be performed in the **Billplz dashboard** —
      the app does not and cannot move funds back for the Billplz provider.

Record the outcome (date, order number, pass/fail) in `PROGRESS.md` under Phase 9
once a live run has been done.
