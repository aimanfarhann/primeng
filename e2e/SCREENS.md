# Screen / Route Inventory

Derived from `sakai-ng/src/app.routes.ts` and its child route files
(`pages/auth/auth.routes.ts`, `pages/pages.routes.ts`, `pages/uikit/uikit.routes.ts`)
— **read from the code, not the checklist**. Cross-referenced against the
section-5 checklist below.

Access tiers: `public` (no guard) · `customer` (`authGuard`) · `admin` (`authGuard` + `adminGuard`).

## Real application screens

| Path | Component | Tier | Reached by |
|---|---|---|---|
| `/shop` | Home | public | static URL |
| `/shop/products` | ProductList | public | static URL |
| `/shop/products?q=…` | ProductList (search) | public | static URL w/ query |
| `/shop/:slug` | ProductDetail | public | seeded product slug (e.g. `aurora-wireless-headphones`) |
| `/shop/cart` | Cart | public | static URL |
| `/shop/checkout` | Checkout | public | requires cart state |
| `/shop/order/:orderNumber` | OrderConfirmation | public | **journey** (place an order) |
| `/shop/track` | TrackOrder | public | static URL (guest lookup form) |
| `/shop/orders` | MyOrders | customer | static URL (rows require seeded orders) |
| `/shop/wishlist` | Wishlist | customer | static URL |
| `/auth/login` | Login | public | static URL |
| `/auth/register` | Register | public | static URL |
| `/auth/forgot-password` | ForgotPassword | public | static URL |
| `/auth/reset-password` | ResetPassword | public | **requires token** (MailHog) |
| `/` (index) | Dashboard | customer/admin | static URL after login |
| `/admin/products` | AdminProducts | admin | static URL |
| `/admin/orders` | AdminOrders | admin | static URL |
| `/admin/inventory` | AdminInventory | admin | static URL |
| `/admin/coupons` | AdminCoupons | admin | static URL |
| `/admin/reviews` | AdminReviews | admin | static URL |
| `/admin/collections` | AdminCollections | admin | static URL |
| `/admin/returns` | AdminReturns | admin | static URL |
| `/admin/reports` | AdminReports | admin | static URL |
| `/admin/audit-log` | AdminAudit | admin | static URL |

### Screens that are dialogs, not routes (reached inside a parent screen)
- **Customer order detail** — dialog inside `/shop/orders` (MyOrders), via `checkout.myOrder()`. No standalone route.
- **Customer return request** — dialog inside `/shop/orders`; requires a **DELIVERED** order.
- **Admin product editor / variant matrix** — dialog inside `/admin/products`.
- **Admin order detail (transition / refund / tracking / invoice)** — dialog inside `/admin/orders`.
- **Admin return detail** — dialog inside `/admin/returns`.

## Cross-reference against the section-5 checklist

### Checklist items with NO matching route (flagged)
| Checklist item | Finding |
|---|---|
| Customer **Profile / account** | No UI route. Backend `/api/me` exists; the account page was deferred (Phase 2 notes). **blocked — screen does not exist.** |
| Customer **Address book** | No UI route. Backend `/api/me/addresses` exists; addresses are entered inline at checkout. **blocked — screen does not exist.** |
| Admin **Categories** | No UI route in the router or nav. Backend `AdminCategoryController` exists but there is no `/admin/categories` screen. **blocked — screen does not exist.** |
| Admin **Customers** | No UI route in the router or nav. Backend `AdminCustomerController` exists but there is no `/admin/customers` screen. **blocked — screen does not exist.** |
| **Search results** | Not a separate route — it is `/shop/products?q=…` (same ProductList component). Covered. |
| Customer **Order detail** / **Product editor** | Dialogs, not routes (see above). Covered within their parent screens. |

### Routes present but NOT on the checklist (noted)
- `/auth/access`, `/auth/error` — Sakai template error/access pages (reachable, template-provided).
- `/landing`, `/notfound`, `/documentation`, `/pages/crud`, `/pages/empty`, `/pages/documentation`, `/uikit/*` — **Sakai starter-template demo pages**, not part of the ecommerce app. Out of functional scope for this smoke pass; `/notfound` is spot-checked (it is the wildcard target).

## Seed state at time of walkthrough (after `docker compose down -v && up`)
- 40 products (ACTIVE), users `admin@sakai.dev` / `user@sakai.dev` / `user2@sakai.dev`.
- **0 orders, 0 reviews, 0 returns** — so order-history, order-detail, return, and review-moderation screens require a journey to create state first (per section 4).
