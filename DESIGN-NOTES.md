# Storefront Landing Page — Design Notes

Standalone design task. Rebuilds the storefront home into a page with a point of view.

> **Route note.** The brief calls the storefront home `/`. In this codebase `/` is the
> authenticated Sakai admin dashboard (`app.routes.ts:34`, behind `authGuard`). The public
> storefront home is **`/shop`** — it sits outside `AppLayout`, which is how the admin
> sidebar/topbar chrome is suppressed. There is no storefront wrapper component; each shop
> page renders its own header inline. `/shop` is the page rebuilt here.

---

## 0. What this store actually sells

Read from the live API (`GET /api/products?size=100`, `GET /api/categories`,
`GET /api/storefront/homepage`) and from `CatalogSeeder.java`, not from memory.

| Fact | Value |
| --- | --- |
| Products | 40, all `ACTIVE` |
| Categories | 5 — Electronics (8), Fashion (10), Home & Living (8), Sports & Outdoors (7), Beauty (7) |
| Brands | 19, all house brands — BoomBox, Calmly, ClearView, Coastal, Everline, Haul, IronCore, KeyForge, Lumino, Lumière, Nestly, Rooted, Soniq, Stride, Summit, Velocity, Verde, VoltPro, Zenith |
| Price range | RM 49.00 – RM 599.00 (`minPrice`); variants step +RM 5.00 each |
| Variants | Colour always; Size on apparel (S–XL) and shoes (7–11) |
| Longest product name | 29 chars — "Echo Noise-Cancelling Earbuds" |
| Currency | MYR, rendered `RM 1,234.56` by `shared/price.pipe.ts` |

**Three findings that decide the design:**

1. **The photography is worthless.** Every image is
   `https://picsum.photos/seed/<slug>/600/600` — a deterministic *random* stock photo. The
   picture attached to "Adjustable Dumbbell 20kg" is not a dumbbell. Any direction that leans
   on product imagery is building on a lie. This is the single hardest constraint.
2. **The copy is auto-generated.** Every description is
   `"<name> — quality <category> from <brand>."` There is no editorial substance in the
   catalog to mine. Editorial restraint would therefore read as "sparse", exactly as the brief
   warns.
3. **The store's actual identity is breadth.** 40 things across 5 unrelated worlds under 19
   in-house brands. It is not a niche shop pretending to be one. Headphones, chinos, duvet
   covers, trekking poles and face serum, all at RM 49–599. Breadth *is* the proposition.

**Data that was missing before this task** (live API at start):

```
hero: null          collections: []      bestSellers: 1 product      every ratingCount: 0
```

So three of the sections the brief requires had nothing real behind them. Seeding fixed
that — see §6.

---

## 1. Direction: kinetic typography as architecture — "The Index"

**Chosen.** Type is the primary visual material. The store is presented as a *typographic
index* of itself: the real names of everything it sells, at display scale, reacting to
pointer and scroll through a variable font's weight and width axes.

**Why this and not the other two.**

- *Editorial restraint* needs editorial substance. Finding 2 says there is none. It would
  ship as a beige void.
- *Neo-brutalism* is cheap to build and high-personality, but it is a costume — nothing in a
  general-merchandise catalogue of dumbbells and hand cream motivates thick borders and hard
  shadows. It would be personality applied *to* the store rather than derived *from* it.
- *Kinetic typography* is the only direction that turns both weaknesses into the material.
  The imagery is meaningless, so demote it. The names are the one piece of genuine,
  specific, non-generated content the catalog owns — "Merino Wool Beanie", "Flux USB-C
  Charger 65W", "Trail Trekking Poles". Set them large and the breadth (finding 3) becomes
  visible in one glance instead of being claimed in a subheadline.

**The thesis in one line:** *this shop's argument is the list itself.*

Everything downstream traces back: quiet colour so type carries the page; a grotesque with a
real width axis; motion that is weight/width interpolation rather than decoration; product
imagery reduced to small supporting stills; copy in a flat inventory voice.

---

## 2. Token system

### Colour — "Counter"

Named for the objects of a shop counter, not for slot positions.

| Token | Hex | Role |
| --- | --- | --- |
| `--counter` | `#E9EBE6` | Page ground. Cool putty grey-green (G > R > B). |
| `--receipt` | `#FBFBF9` | Raised surfaces: cards, the index panel, sticky header. |
| `--ink` | `#16181C` | All display and body type. Also the ground of the closing band + footer. |
| `--stamp` | `#2B4CFF` | The one interaction colour. Links, focus ring, hover state, price emphasis on hover. |
| `--rule` | `#7F8579` | Drawn structure — dividers, card edges. Deliberately *visible*, not hairline. |
| `--muted` | `#55594F` | Secondary text: brand, category, captions, meta. |

Measured contrast (sRGB, WCAG 2.1):

```
ink     on counter  14.80    receipt on stamp     5.66
muted   on counter   5.97    counter on stamp     4.88
stamp   on counter   4.88    receipt on ink      17.15
ink     on receipt  17.15    counter on ink      14.80
muted   on receipt   6.92    rule    on counter   3.16  (non-text, 1.4.11)
```

One rule falls out of this: **`stamp` on `ink` is 3.03** — fine as a graphic/focus ring or at
≥24px, never as body text. On the ink band, text is `receipt`/`counter` and `stamp` appears
only as fills and rules.

### Type

| Face | Axes used | Role | Why |
| --- | --- | --- | --- |
| **Archivo** | `wght 100–900`, `wdth 62–125` | Display — hero statement, index rows, section heads | A signage/grotesque with a genuine **width** axis. The width axis is not decoration here: it is the mechanism the whole direction runs on. Compressing a row to `wdth 72` and expanding the hovered one to `wdth 110` is how the index behaves. Very few Google faces expose wdth. |
| **Instrument Sans** | `wght 400–700` | Body — descriptions, review text, footer copy | Humanist grotesque, slightly warmer and rounder than Archivo, so it reads as a different voice at text size rather than as "the same font smaller". Chosen specifically *instead of* Inter, which is the default tell. |
| **DM Mono** | `400`, `500` | Utility — prices, SKU-ish meta, counts, labels | Money in a mono with tabular figures reads as a price tag, and it locks the palette's "counter/receipt" naming to something visible. Tabular width also means a price can change on hover with zero layout shift. |

Loaded from Google Fonts with `display=swap` and `preconnect` to `fonts.gstatic.com`.
Verified the variable woff2 (`font-weight: 100 900; font-stretch: 62% 125%`) is what gets
served, not static instances.

**Scale** (fluid via `clamp`, 390px → 1440px):

| Step | Size | Face / axes | Use |
| --- | --- | --- | --- |
| Display | `clamp(2.75rem, 9vw, 7.5rem)` | Archivo 800 / wdth 105, `-0.03em` | Hero statement |
| Index row | `clamp(1.25rem, 3.4vw, 2.75rem)` | Archivo 500 / wdth 78 → 108 on hover | The signature |
| Section head | `clamp(1.5rem, 3vw, 2.25rem)` | Archivo 700 / wdth 92, `-0.02em` | `<h2>` |
| Lead product | `clamp(1.5rem, 2.6vw, 2rem)` | Archivo 600 / wdth 96 | Best-seller lead |
| Body | `1rem / 1.6` | Instrument Sans 400 | Prose |
| Small | `0.8125rem / 1.5` | Instrument Sans 500 | Meta |
| Price | `0.9375rem` | DM Mono 500, `0.02em` | All money |
| Label | `0.6875rem` | DM Mono 400, `0.14em`, uppercase | Eyebrows, counts |

> **As shipped, the scale moved.** Three values changed during the build and the table above
> is left as planned so the change is visible. Display came down to
> `clamp(2.75rem, 8vw, 6.5rem)` when the hero became two columns — the headline has a narrower
> column to live in. The index row settled at `clamp(1.0625rem, 2.4vw, 1.5rem)`, expanding to
> `wdth 112` on hover rather than 108. The lead product went *up*, to
> `clamp(1.5rem, 3vw, 2.5rem)`, after critique round 2 (section 9). Also worth knowing: the
> Sakai theme sets a **14 px root**, so every `rem` here renders 12.5% smaller than the table
> implies.

### Layout

Single 1200px measure, 24px gutter (16px on mobile), 8px baseline unit. Sections are
separated by a 2px `--rule` line rather than by whitespace alone — the page should read as
*constructed*. Corner radius is a flat **4px** everywhere: enough to disown the broadsheet
look, small enough not to soften the grotesque.

```
┌──────────────────────────────────────────────────────────┐
│ SAKAI          index · wishlist · cart(2)      [sticky]  │  header, --receipt
├──────────────────────────────────────────────────────────┤
│                                                          │
│  EVERYTHING                                              │  hero statement
│  THE SHOP                                                │  Archivo 800, static text
│  SELLS.                                                  │  = LCP, no network
│                                                          │
│  40 products · 5 categories · 19 brands   [Browse all →] │  live counts, mono
│                                                          │
│ ┌──────────────────────────────────────────────────────┐ │
│ │ Adjustable Dumbbell 20kg   IronCore Sports  RM 449.00│ │   ◄── THE SIGNATURE
│ │ Aroma Diffuser 300ml        Calmly   Home   RM 129.00│ │   40 real rows
│ │ Aurora Wireless Headphones   Soniq   Elec   RM 249.00│ │   width/weight react
│ │ ...                                                  │ │   to hover + scroll
│ └──────────────────────────────────────────────────────┘ │
├──────────────────────────────────────────────────────────┤
│ MOVING FASTEST                              /bestSellers │
│ ┌────────────────┐ ┌────────┐┌────────┐┌────────┐        │  lead 2× + supporting
│ │  lead product  │ │        ││        ││        │        │
│ └────────────────┘ └────────┘└────────┘└────────┘        │
├──────────────────────────────────────────────────────────┤
│ JUST LANDED                                 /newArrivals │
│ ┌────┐┌────┐┌────┐┌────┐  ← overflow scroll on mobile    │
├──────────────────────────────────────────────────────────┤
│ COLLECTIONS                                 /collections │
│ ┌───────────────────────┐┌───────────────────────┐       │  heroImage + description
├──────────────────────────────────────────────────────────┤
│ WHAT BUYERS SAID              /products/{id}/reviews     │
│ ┌────────────┐┌────────────┐┌────────────┐               │  real approved reviews
├──────────────────────────────────────────────────────────┤
│                                              ink band    │
│  Start with the list.            [Browse all products →] │  closing CTA
│  ───────────────────────────────────────────────────     │
│  Categories      Brands (19)      Shop        Sakai       │  designed footer
└──────────────────────────────────────────────────────────┘
```

### Signature

**The hero index.** One element. Every other section is deliberately quiet — plain cards,
one accent, no second idea — so the index is the thing the page is remembered by. If a later
section starts competing for attention, the section is wrong.

---

## 3. Self-critique of the plan, before building

Checked against every banned default in the brief.

| Banned | Verdict |
| --- | --- |
| Cream `#F4F1EA` + serif display + terracotta `#D97757` | **Clear.** Ground is `#E9EBE6`, a cool putty (G > R > B) where cream is warm (R > G > B). Display is a grotesque, not a serif. Accent is ultramarine. |
| Near-black bg + acid-green / vermilion accent | **Clear.** Light ground; ink appears only as one closing band. |
| Broadsheet: hairline rules, 0 radius, dense columns | **At risk — revised, see below.** |
| Full-bleed stock hero photo, centred headline, two buttons | **Clear.** Hero is text-only and left-aligned; no image; one CTA. |
| `01 / 02 / 03` markers on non-sequences | **At risk — revised, see below.** |
| Gradient blobs / glassmorphism | **Clear.** No gradients at all. |
| "Why shop with us" icon triad | **Clear.** Not in the architecture. |
| Fake urgency / invented social proof | **Clear.** Reviews are real rows in `reviews` with `APPROVED` status, written by users with genuine `DELIVERED` orders for the product. Counts are `COUNT(*)`. |
| Emoji as iconography | **Clear.** PrimeIcons only, and sparingly. |

**Revision 1 — the index was drifting into a broadsheet.** A dense typographic list of 40
items, left-aligned, separated by rules, is two decisions away from the banned newspaper
look. Changed before building:

- Rules are **2px `--rule`**, a drawn line at 3.16:1, not a 1px hairline.
- Radius is **4px**, not 0, on every surface.
- The index is **one column with 56px rows**, not multi-column dense-set type. It is a
  signage board, not a classifieds page.
- Row meta is right-aligned in a mono column, which reads as a price list — a different
  reference than a newspaper.

**Revision 2 — dropped numbering from the index rows.** An index invites `01 … 40`, and 40
products genuinely *are* an enumeration, so it would arguably survive the letter of the ban.
It would still land as the tell. The rows now carry **brand · category · price** instead,
which is information a shopper wants rather than decoration.

**Revision 3 — the hero cannot depend on the network.** No SSR, and the index needs
`GET /api/products?size=100`. If the statement waited on that, the first impression would be
an empty box. The display statement is therefore **static text in the template**, and it is
the deliberate LCP element. The live counts and index rows fill in underneath it into
pre-reserved, fixed-height slots.

**One more, self-imposed:** "40 products / 5 categories / 19 brands" must be *computed* from
the API response, never hardcoded, or it becomes a lie the first time someone adds a product.

---

## 4. Motion doctrine

**One orchestrated moment: the index resolving.** On load, the hero index's rows animate
from `wdth 62 / wght 200` (thin, compressed, pale) to their resting `wdth 78 / wght 500`,
staggered 22ms apart and capped at the fourteenth row so the cascade reads as one gesture
rather than a long queue. It looks like an inventory settling into place. That is the whole
arrival budget — nothing else on the page fades, rises or reveals on load.

The cascade is opt-in per row list (`<app-product-rows [settle]="true">`) and **only the hero
index opts in**. New arrivals and the collection panels reuse the same component without it,
which is what keeps "one orchestrated moment" true rather than aspirational.

- **CSS only, no library.** `@keyframes` on `font-variation-settings` plus transitions.
- **Dropped from the plan: scroll-driven reveals.** §2 proposed `animation-timeline: view()`
  for section entrances. Cut during the build for two reasons: it would have been a *second*
  arrival moment competing with the index cascade, and it is not needed — the page has
  enough structure without motion carrying it. The plan was wrong; the page is better for it.
- **Hover is the same gesture, inverted:** the hovered row expands to `wdth 112 / wght 750`
  and takes `--stamp`; its neighbours stay put. Product cards raise their add-to-bag
  affordance from 0.55 to full opacity and widen the product name. One easing everywhere —
  `cubic-bezier(.2,.6,.2,1)` at 240ms.
- **`prefers-reduced-motion: reduce`** sets `animation: none` and `transition: none` on
  everything under `.storefront`. Verified in the audit: `.row__name` computes
  `animation-name: none`, `transition-duration: 0s`, and its resting
  `font-variation-settings: "wdth" 78, "wght" 500` with `opacity: 1` — the still page is
  fully composed, not caught mid-animation. Hover still changes width, weight and colour,
  instantly, so the affordance survives.
- **No CLS from motion.** Nothing animates `width`, `height`, `margin` or in-flow position.
  A row's glyphs get wider on hover, so every row is a fixed-height box with
  `overflow: hidden` and a tabular mono meta column — the box cannot resize. Measured
  contribution of motion to CLS: zero (see §7).

---

## 5. What was built

| File | What it is |
| --- | --- |
| `sakai-ng/src/app/pages/shop/home.ts` | The landing page. Composes the sections; owns the data loading. |
| `…/shop/landing/landing.css` | Tokens, type utilities, the one CTA style, the shared `.surface`, and the above-the-fold geometry. Registered as a global stylesheet in `angular.json`, scoped by the `.storefront` class the page root carries. |
| `…/landing/product-rows.ts` | **The page's core idiom** — products as typographic rows. Used three times: hero index, new arrivals, collection membership. |
| `…/landing/product-index.ts` | The signature. Groups `product-rows` by category with the counts. |
| `…/landing/product-figure.ts` | The merchandised card, with the real add-to-bag affordance. |
| `…/landing/collection-panel.ts` | A collection as an editorial surface. |
| `…/landing/review-note.ts` | One verified review. |
| `…/landing/storefront-header.ts` | Sticky header. |
| `…/landing/product-search.ts` | Hand-rolled ARIA combobox with live suggestions. |
| `…/landing/storefront-footer.ts` | Closing CTA band and the designed footer. |
| `e2e/landing-audit.mjs` | The audit behind sections 7–9: screenshots, vitals, reduced motion, keyboard traversal. |

Three implementation decisions worth recording:

**`p-autocomplete` was replaced with a hand-rolled combobox.** The PrimeNG widget carries the
Sakai theme's type and colour and cannot be made to speak this page's system. The replacement
implements the ARIA combobox pattern properly — `role="combobox"`, `aria-expanded`,
`aria-activedescendant`, arrow keys, Enter, Escape — so the search suggestions the old home
had are kept rather than quietly dropped.

**Add-to-bag has to resolve the product first.** A `ProductSummary` carries no variants, so a
card cannot know whether there is a colour to choose. On click it fetches the product: one
active variant goes straight into the cart, anything with a real choice sends the shopper to
the picker. Guessing a colour on the customer's behalf would be worse than a second click.
Verified: "Charcoal Detox Mask" (one variant) adds and the cart badge increments; "Classic
Cotton Tee" (twelve variants) answers "Choose options".

**The landing tokens are a global stylesheet, not `:host` styles.** Including them per
component duplicated ~2.5 kB six times and pushed two components past the CLI's 2 kB
per-component style budget. Scoping them under `.storefront` instead means one copy, nothing
can reach the admin app, and the production build is warning-free without moving the budget.

---

## 6. Data that had to be seeded

Three of the sections the brief requires had nothing behind them. Rather than fake content,
the data was seeded — the backend work is small, and the alternative was inventing social
proof, which the brief rightly forbids.

| Seeder | What it creates | Why it was needed |
| --- | --- | --- |
| `order/DemoOrderSeeder.java` | 8 named customer accounts, 21 DELIVERED orders across the last 30 days | Best sellers ranks by units sold in PAID+ orders. There was exactly **one** qualifying order, so the section ranked a single product. It also underpins the review gate. |
| `review/ReviewSeeder.java` | 18 APPROVED reviews across 10 products | Every `ratingCount` in the catalog was 0 — no ratings on cards, no trust section. |
| `collection/CollectionSeeder.java` | 3 collections with descriptions, hero images and membership | Zero collections existed, so `hero` was null and `collections` was empty. |

**The verified-purchase badge is not a claim this task invented.** `ReviewSeeder` calls
`OrderRepository.hasQualifyingPurchase` for every review before writing it and skips — with a
warning — any that does not clear the gate, the same check the public API enforces. A seeded
review is exactly as verified as one left through the UI.

Honesty notes on the seeded content:

- Review copy is in the store's voice and **includes the complaints** — a 3-star on Court
  Sneakers for running small, a chipped mug, a fiddly serum dropper, a short lamp cable. A wall
  of five stars is the thing shoppers have learned to distrust. Store-wide result: 18 reviews,
  ratings spanning 3 to 5.
- Collection hero images are `picsum.photos`, the same placeholder source the catalog already
  uses. Real art direction is a content job; pretending otherwise would repeat the lie the
  product photography already tells.
- Seeded orders do **not** decrement stock. They are historical records and the inventory
  ledger starts the day the shop opened. Recorded in the seeder's javadoc.
- All three seeders are idempotent — by order-number prefix (`SEED-`), by (product, author)
  pair, and by collection count respectively. The review seeder is deliberately idempotent per
  review rather than per table, so an unrelated review left behind by a test cannot suppress
  the whole seed, which is exactly what happened on the first run.

**Still requiring backend work, and not faked here:** there is no storefront route or client
consumer for `GET /api/collections/{slug}`, so a collection panel lists its products inline
instead of linking to a collection page. And there is no store-wide review feed, so the page
asks for the reviews of the three most-reviewed products by id. Both use real endpoints doing
real work; neither section is stubbed.

---

## 7. Measurements

Measured against the **production bundle** (`ng build --configuration production`, served
statically on :4200 so the API's CORS origin matches), Chromium, via `e2e/landing-audit.mjs`.

| | Desktop 1440x900 | Mobile 390x844 |
| --- | --- | --- |
| **LCP** | 224 ms | 172 ms |
| **LCP element** | `h1.hero__statement` | `h1.hero__statement` |
| **CLS** | **0.0016** | **0.0031** |
| Page height | 5726 px | 8471 px |
| Console errors | none | none |

The LCP element is the one it was designed to be: static text in the template, no network
dependency, no image. Both CLS figures are far inside the 0.1 "good" threshold.

**Measure against production, not `ng serve`.** Angular injects component styles from
JavaScript, so the dev server invents layout shifts the shipped bundle does not have. An early
0.14 reading on the dev server sent this in the wrong direction for a while.

**How CLS got from 0.146 to 0.002.** Three hypotheses were wrong before the right one:

1. *Wrong:* the hero grid's `align-items: end` amplifying the display font's swap. Changed to
   `start` anyway — bottom-anchoring a 91 px headline to a column whose height depends on font
   metrics is fragile regardless — but the number did not move.
2. *Wrong:* text styles with no declared line box. Explicit `line-height` was added to every
   utility style, which is correct and worth keeping, but was not the cause.
3. *Right:* **the footer rendered just inside the fold on an otherwise-empty page and was then
   thrown 2700 px down when the catalog arrived** — a full-distance shift over a near-full
   impact fraction, essentially the whole 0.146. Frame-by-frame geometry capture found it:
   `.hero__index` measured 23 px at 145 ms, 335 px at 194 ms and 1338 px at 393 ms.

The fix is one rule in the render-blocking sheet: `.hero__index { min-height: 70vh }`. The
index reserves most of a viewport before its data lands, so the footer starts below the fold
and nothing a visitor can see ever moves. The loaded index is always taller than the
reservation, so it costs nothing afterwards.

Two smaller reservations exist for the same reason: `.hero__sub` reserves three lines because
the fallback face sets that copy to three and Instrument Sans to two, and `.hero__stats`
reserves two lines for the live counts.

**Other performance decisions**

- Every image is `loading="lazy"` with explicit `width`/`height`. Nothing above the fold is an
  image, so there is no eager hero image to exempt — the hero is type.
- Fonts: `display=swap`, `preconnect` to `fonts.gstatic.com`, one variable woff2 per family.
- Ten requests for a fully merchandised page: `/categories`, five `/products?categorySlug=…`
  (the index, and the per-category counts are then the server's rather than inferred),
  `/storefront/homepage`, and three review calls.

**Accessibility, verified rather than asserted**

- **Contrast:** every text style sampled from the rendered page and checked against WCAG AA at
  its actual computed size and weight. **27 of 27 pass.** Tightest are `.note__score` (5.66
  against 3.0 required) and `.hero__sub` / `.section-note` (5.97 against 4.5).
- **Keyboard:** 90 tab stops traversed, **0 without a visible focus indicator**. The search
  field suppresses its own outline so the ring can be drawn around the field and its submit
  button together, via `.search:has(.search__field:focus-visible)`.
- **Reduced motion:** verified by computed style under `reducedMotion: 'reduce'`, not by
  reading the CSS back.
- Semantic landmarks (`header`/`main`/`footer`/`nav`), one `h1`, an `h2` per section, `h3` per
  card and index group. Alt text names the product and its brand. Add-to-bag state changes are
  announced through a `role="status"` region.

**No regressions:** `ng build --configuration production` is clean — the only warning is the
pre-existing initial-bundle budget, which measured 2.12 MB before this work and 2.10 MB after.
The Playwright walkthrough passes 10/10 public, 11/11 admin, 4/4 customer, 9/9 journeys. The
`public > home` assertion was updated because it asserted the old "Welcome to Sakai Shop"
fallback heading that this rebuild deliberately removes.
`AuthIntegrationTest.passwordResetChangesCredentials` fails, but it fails identically on a
clean tree with these changes stashed — pre-existing, not caused here.

---

## 8. Critique round 1

Screenshot: [`docs/landing/landing-round1-desktop.png`](docs/landing/landing-round1-desktop.png).
(`e2e/screenshots/` is gitignored, so the deliverable images live under `docs/landing/`;
the full set including mobile and fold crops is written there by the audit.)

The first capture was worthless, and worth recording anyway: `landing.css` had been registered
in `angular.json`, but `ng serve` does not pick up `angular.json` changes without a restart, so
the page rendered with no tokens, no CTA style and no card surfaces. Restarted, re-shot, and
added a lazy-image scroll pass to the audit — a full-page screenshot does not scroll, so every
`loading="lazy"` image below the fold was blank in the first attempt.

Then, looking at the real thing:

**1. The signature was below the fold — the worst problem.** The hero statement ran the full
1200 px measure and the index did not start until y=690 on a 900 px viewport, leaving two rows
visible. The element the page is supposed to be remembered by was not what the eye landed on;
a big headline was, and a big headline is not a differentiated idea. The right 40% of the hero
was also simply empty from y=140 to y=680.

**2. The middle of the page reverted to stock ecommerce.** Best sellers, new arrivals and
collections were three consecutive grids of grey squares. Best sellers had hierarchy; **new
arrivals was eight identical cards — exactly the "dumped grid" the brief bans.** With the logo
removed, the top third was distinctive and the middle third was anybody's store. The direction
was stated in the hero and then abandoned.

**3. The mobile header clipped the cart.** At 390 px the search box would not shrink below its
intrinsic width and pushed the cart icon off the right edge. A shopping page that hides the
cart on a phone is broken, not imperfect.

**4. The search input had no visible focus ring.** `outline: none` on the field, with only a
border-colour change on the wrapper as a cue. The traversal caught it: 1 of 90 stops with no
indicator.

**5. The closing headline rendered steel-blue, not white.** A bare `h2` picking up the app
theme's heading colour instead of the band's own.

**6. CLS was 0.006/0.014 and the numbers were not trustworthy** — taken against the dev server,
which turned out to be measuring something the shipped bundle does not do.

**Changed before round 2:** hero split into a two-column grid so the statement, the copy and
the CTA share the first screen and the index rises about 200 px; display size capped at
6.5rem; new arrivals rebuilt as one figure plus a typographic list, reusing the index idiom;
the row renderer extracted to `product-rows.ts` and reused in three places; the search
extracted to `product-search.ts` with a proper focus ring; mobile header allowed to shrink;
closing headline given an explicit colour; explicit `line-height` added to every utility style.

---

## 9. Critique round 2

Screenshot: [`docs/landing/landing-round2-desktop.png`](docs/landing/landing-round2-desktop.png).

The structure was working. The index now starts at y=490 with six rows above the fold, the page
had come down from 6576 px to 5697 px, and "Just landed" reads as a list rather than a second
grid. The mobile header shows all four controls. What was left:

**1. The page's biggest element contradicted the page's own thesis.** The best-seller lead card
spanned two grid columns and two rows and was almost entirely a photograph — of a lion, for a
cotton t-shirt. The direction exists *because* the photography is meaningless. Giving a random
stock photo the largest, most prominent area on the page argued the opposite of everything the
hero says. **Fixed:** the lead card now leads with type — brand label, then the product name at
up to 2.5rem, then the price, with the photograph moved below the name where it takes whatever
vertical slack is left. It supports the card instead of being it.

**2. Remove one thing — the colour-on-hover image reveal.** Product images sat desaturated and
returned to full colour on hover. It was defensible, in that it neutralises meaningless
photography by default, but it was a *second* interaction language running alongside the
type-axis animation, and it rewarded engagement by re-centring attention on the least
meaningful thing on the card. **Cut.** Images are now permanently desaturated. The hover that
remains is the one that means something: the name widens and takes the accent, and the
add-to-bag affordance comes up to full strength.

**3. New arrivals was still unbalanced** — a short card beside a seven-row list, with dead space
underneath the card. **Fixed** by giving that figure the lead treatment, so it stretches to
match the list and gets the same type-first hierarchy.

**4. The add-to-bag label was 11.4 px.** The app's root font size is 14 px, not 16, so the whole
rem scale renders 12.5% smaller than specified — fine everywhere except the one element that is
a button. **Fixed:** bumped to `0.875rem`.

**Still true and accepted:** the collection panels' hero images are placeholders and they look
like placeholders. That is a content problem, flagged in section 6, not something to solve by
hiding the images.

**The logo-removed test, honestly.** The hero and the index would not be mistaken for another
store — a full typographic index of a catalogue, with a width axis animating on hover, is not
something a template produces. The collections and reviews sections are competent rather than
distinctive; they are deliberately quiet so the index can land, which is the direction working
as intended, but it is fair to say the bottom third carries the page's personality less than
the top two thirds do.

Final screenshots: [`docs/landing/landing-final-desktop.png`](docs/landing/landing-final-desktop.png),
[`landing-final-mobile.png`](docs/landing/landing-final-mobile.png), and the above-the-fold
crops [`landing-final-desktop-fold.png`](docs/landing/landing-final-desktop-fold.png) and
[`landing-final-mobile-fold.png`](docs/landing/landing-final-mobile-fold.png).
