# UI Re-Verification — Visual & Layout Pass

Hand-authored from **viewing every screenshot** (not just DOM presence). Chromium; dev
stack (:4200 storefront, :8080 API, MailHog :8025); database reset to seed
(`docker compose down -v && up --build api`) before the run. Screenshots at desktop
**1440×900** and mobile **390×844** in `e2e/screenshots/{tier}-{screen}[-mobile].png`,
captured with CSS animations frozen and the network settled.

**Container code check (section 0):** the rebuilt `sakai-api` runs the return-reason
fix (`dcf361b`) — `POST /api/me/orders/{n}/returns` with an invalid `reason` returns
**400, not 500** (verified live end-to-end). ng serve was restarted clean on current code.

## Verdict

**28 reachable screens reviewed — 0 are visually broken.** No layout collapse, no
unstyled/raw-HTML content, no overlapping or clipped desktop elements, no broken PrimeNG
components, no missing images. Tailwind + PrimeNG styling is intact across storefront and
admin. 4 checklist items remain **blocked** (no route exists — see below).

### ⚠️ Correction to the previous pass's impression
The storefront product images **load correctly** (external stock photos). If the app
looked like it had "empty grey boxes", that was a **screenshot-timing artifact** — images
hadn't finished loading when the earlier shots were taken. After adding a network-settle
wait before capture, every product card and the product-detail hero show real photos. This
was the most likely source of the "looks broken" impression, and it is **not** a UI defect.

## Screens that look broken

**None.** Every reachable screen renders correctly and is properly styled at 1440×900.

What *does* deserve your attention (none are layout breakage — grouped by kind):

| # | Kind | Screen(s) | What / why | Screenshot |
|---|---|---|---|---|
| 1 | Wrong content for tier | `customer-dashboard` (`/`) | A logged-in **customer** lands on the Sakai **admin** dashboard: the sidebar shows admin-only links (Products, Orders, Inventory, Coupons, Reviews, Collections, Returns, Reports, Audit Log) and the widgets are **template demo data** (Recent Sales "Bamboo Watch", "Richard Jones purchased…", Revenue Stream chart, Best-Selling). Admin *routes* are `adminGuard`-protected (clicking redirects), but the **menu is not role-filtered** and the dashboard shows placeholder data, not customer content. Styled fine; wrong content. | `customer-dashboard.png` |
| 2 | Mobile usability | all admin tables (`admin-products`, `admin-reports`, `admin-orders`, `admin-inventory`, …) | At 390px the data tables **overflow horizontally** — rightmost columns (Status, edit/delete, Threshold, Revenue, AOV) are clipped and need horizontal scroll. Content is reachable (scrollable), KPI cards + sidebar reflow correctly. Minor polish, not breakage. | `admin-products-mobile.png`, `admin-reports-mobile.png` |
| 3 | Cosmetic copy | `login` | Card header reads "**Welcome to PrimeLand!**" — leftover Sakai template copy (register correctly says "Join the Sakai Shop"). | `public-login.png` |
| 4 | Cosmetic copy | `notfound` | Stock Sakai 404 with **lorem-ipsum** cards (FAQ / Solution Center / Permission Manager, "Ultricies mi quis hendrerit dolor"). | `public-notfound.png` |

### Broken UI vs empty-because-no-data (explicitly distinguished)
- `admin-collections` → "No collections." — **no collections are seeded** (verified: admin API returns 0). Legitimate empty state; the storefront home falls back to best-sellers/new-arrivals. Not a UI bug.
- `cart`, `wishlist` → empty-state cards — **intentional empty states**, correctly styled.
- Home "Best sellers" shows 1 card — **data** (only one product has a sale). Not a bug.

## Results by tier

Legend: functional = the 8 checks (nav, no pageerror, no console error, no failed API, content present, no error toast, spinners resolved, screenshot); visual = eyeballed from the screenshot.

### public
| Screen | Func | Visual | What's shown | Issues |
|---|---|---|---|---|
| home | ✅ | ✅ | Header (logo/search/wishlist/cart), hero CTA, "Best sellers" + "New arrivals" product grids with **loaded photos**, ratings, RM prices | Last card's price sits slightly low (minor card-height variance) |
| product-listing | ✅ | ✅ | Left Filters card (search/category/price/apply/reset), 3-col product grid, "40 products", sort, pagination | — |
| search-results | ✅ | ✅ | `?q=aurora` → "1 products", matching card | — |
| product-detail | ✅ | ✅ | 2-col: hero image (loaded) + info (brand, title, rating, price, colour variants, add-to-cart); frequently-bought / related grids; ratings distribution | — |
| cart | ✅ | ✅ | "Your cart" + empty-state card | Intentional empty state |
| checkout | ✅ | ✅ | (in journey) address + shipping + coupon + summary + "Place order & pay" | Direct-nav with empty cart 400s (prior pass finding) |
| track-order | ✅ | ✅ | Order-number + email lookup form | — |
| login | ✅ | ✅ | Auth card, email/password, remember-me, demo accounts | Copy "PrimeLand" (#3) |
| register | ✅ | ✅ | Name/email/password, "Join the Sakai Shop" | — |
| forgot-password | ✅ | ✅ | Email + "Send reset link" | — |
| notfound | ✅ | ✅ | Styled 404 with cards + "Go to Dashboard" | Lorem-ipsum copy (#4) |

### customer
| Screen | Func | Visual | What's shown | Issues |
|---|---|---|---|---|
| dashboard (`/`) | ✅ | ⚠️ | Sakai admin dashboard: admin sidebar + demo widgets (Recent Sales, Revenue Stream chart, Best Selling, Notifications) | Wrong content for a customer (#1) |
| order-history | ✅ | ✅ | "My orders" cards (DELIVERED, Invoice, Request return) + "My returns" cards (status + timeline + Cancel) | — |
| wishlist | ✅ | ✅ | "My wishlist" + empty-state | Intentional empty state |
| profile-account | ⛔ blocked | — | No UI route (backend `/api/me` only) | Screen does not exist |
| address-book | ⛔ blocked | — | No UI route (backend `/api/me/addresses` only) | Screen does not exist |

### admin
| Screen | Func | Visual | What's shown | Issues |
|---|---|---|---|---|
| dashboard (`/`) | ✅ | ✅ | KPI cards (Orders/Revenue/Customers/Active/Low-Stock) + demo widgets + chart | Widgets below KPIs are template demo data |
| products | ✅ | ✅ | Table (Name/Brand/Price/Status badges/actions), Export/Import CSV + New Product, pagination | Table clips on mobile (#2) |
| inventory | ✅ | ✅ | Table with On-hand/Reserved/Available badges + inline ± adjust spinner per row | Table clips on mobile (#2) |
| orders | ✅ | ✅ | Orders table (DELIVERED badge, view), status filter | Table clips on mobile (#2) |
| coupons | ✅ | ✅ | 2 seeded coupons (WELCOME10/SAVE20), Active badges, edit/delete | — |
| reviews | ✅ | ✅ | Review-moderation queue (status filter) | — |
| collections | ✅ | ✅ | "No collections." empty state + New Collection | Empty = no seed data, not a bug |
| returns | ✅ | ✅ | Returns table (DAMAGED/REQUESTED badges, view) | Table clips on mobile (#2) |
| reports | ✅ | ✅ | 6 KPI cards (Gross/Refunds/Net/Orders/Units/AOV), By-day, Top products, Revenue by category, Low stock | Tables clip on mobile (#2) |
| audit-log | ✅ | ✅ | Audit table (When/Admin/Action POST/Path/Status 200) with real transition rows | — |
| categories | ⛔ blocked | — | No UI route/nav (backend `AdminCategoryController` only) | Screen does not exist |
| customers | ⛔ blocked | — | No UI route/nav (backend `AdminCustomerController` only) | Screen does not exist |

### journey (stateful — reached via the real flows)
| Screen | Func | Visual | What's shown | Issues |
|---|---|---|---|---|
| order-confirmation | ✅ | ✅ | Green check, "Thank you! Your order is paid.", order #, PAID badge, Continue shopping (reached via mock-gateway pay) | — |
| return-request | ✅ | ✅ | Centered "Request a return" modal (reason, item + qty spinner, note, Submit) over My-orders | — |
| admin-return-detail | ✅ | ✅ | "Return" dialog (order/reason/note, item line, Approve/Reject, timeline) over Returns table | — |
| review-moderation | ✅ | ✅ | Pending "Smoke review" row (product, author, stars, Approve/Reject) | — |
| reset-password | ✅ | ✅ | "Set a new password" form | Captured with a placeholder token — the MailHog email was rate-limited after repeated forgot-password runs; the SCREEN renders correctly |

## Mobile (390×844) summary
- **Storefront** (home, product-detail, listing): reflow correctly — grids go 1–2 columns, the custom product-detail 2-column stacks to one, images load. Good.
- **Admin**: sidebar collapses to a hamburger and KPI cards reflow to 2 columns (good), but **data tables overflow/clip their rightmost columns** (horizontally scrollable). Minor polish (#2).
- No gross mobile breakage on any screen.

## Notes
- Screenshots (desktop + mobile) are in `e2e/screenshots/` (gitignored — review locally).
- Re-run: `docker compose up -d` + `(cd sakai-ng && npm start)`, then `cd e2e && npx playwright test`.
- Nothing in this pass was fixed — findings only, per the rules. Item #1 (customer sees admin nav/dashboard) is the one I'd flag first for a product decision.
