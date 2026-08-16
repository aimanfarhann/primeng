import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterModule } from '@angular/router';
import { forkJoin, map, of, switchMap } from 'rxjs';
import { CartService } from '@/app/core/cart/cart.service';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { CategoryResponse, HomepageResponse, ProductSummary } from '@/app/core/catalog/catalog.models';
import { ReviewService } from '@/app/core/review/review.service';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';
import { CollectionPanel } from './landing/collection-panel';
import { IndexGroup, ProductIndex } from './landing/product-index';
import { ProductFigure } from './landing/product-figure';
import { ProductRows } from './landing/product-rows';
import { ReviewNote, ReviewOnProduct } from './landing/review-note';
import { StorefrontFooter } from './landing/storefront-footer';
import { StorefrontHeader } from './landing/storefront-header';

/** How many best sellers the lead-plus-supporting grid is built for. */
const BEST_SELLER_SLOTS = 5;

/** How many products the review section quotes, one review each. */
const QUOTED_PRODUCTS = 3;

/**
 * The storefront landing page.
 *
 * The design direction and every decision behind it are recorded in
 * docs/DESIGN-NOTES.md. In short: the catalog's photography is unrelated stock and
 * its descriptions are generated, so the product *names* are the only genuine
 * material the shop owns — and the page is built to put them first, as a
 * typographic index of everything on sale.
 */
@Component({
    selector: 'app-home',
    standalone: true,
    imports: [RouterModule, PricePipe, StorefrontHeader, ProductIndex, ProductRows, ProductFigure, CollectionPanel, ReviewNote, StorefrontFooter],
    template: `
        <div class="page storefront">
            <app-storefront-header />

            <main id="main">
                <section class="hero" aria-labelledby="hero-statement">
                    <div class="hero__say">
                        <p class="hero__eyebrow label">Sakai Store</p>
                        <h1 class="hero__statement" id="hero-statement">Everything<br />the shop sells,<br />in one list.</h1>
                    </div>
                    <div class="hero__aside">
                        <p class="hero__sub">Headphones to hand cream, every one of them our own label. Scan the list, or search for the thing you came in for.</p>
                        <p class="hero__stats" aria-live="polite">
                            @if (productCount() > 0) {
                                <span>{{ productCount() }} products</span>
                                <span class="hero__dot" aria-hidden="true">·</span>
                                <span>{{ categories().length }} categories</span>
                                <span class="hero__dot" aria-hidden="true">·</span>
                                <span>{{ brands().length }} brands</span>
                                <span class="hero__dot" aria-hidden="true">·</span>
                                <span>{{ priceFloor() | price }} to {{ priceCeiling() | price }}</span>
                            }
                        </p>
                        <a class="cta" routerLink="/shop/products">
                            Browse all products
                            <span class="cta__arrow" aria-hidden="true">&rarr;</span>
                        </a>
                    </div>

                    <div class="hero__index">
                        <app-product-index [groups]="indexGroups()" />
                    </div>
                </section>

                @if (bestSellers().length) {
                    <section class="band" aria-labelledby="best-sellers">
                        <header class="band__head">
                            <p class="label">Last 30 days</p>
                            <h2 class="section-head" id="best-sellers">Moving fastest</h2>
                            <p class="section-note">Ranked by units actually sold, not by what we would like to shift. The five in front right now.</p>
                        </header>
                        <div class="lead-grid">
                            <div class="lead-grid__lead">
                                <app-product-figure [product]="bestSellers()[0]" [lead]="true" />
                            </div>
                            @for (product of bestSellers().slice(1); track product.id) {
                                <app-product-figure [product]="product" />
                            }
                        </div>
                    </section>
                }

                @if (newArrivals().length) {
                    <section class="band" aria-labelledby="new-arrivals">
                        <header class="band__head">
                            <p class="label">Newest first</p>
                            <h2 class="section-head" id="new-arrivals">Just landed</h2>
                            <p class="section-note">The most recent additions to the shelf, newest at the top.</p>
                        </header>
                        <div class="split">
                            <div class="split__figure">
                                <app-product-figure [product]="newArrivals()[0]" [lead]="true" />
                            </div>
                            <div class="split__rows">
                                <app-product-rows [products]="newArrivals().slice(1)" />
                            </div>
                        </div>
                    </section>
                }

                @if (collections().length) {
                    <section class="band" aria-labelledby="collections">
                        <header class="band__head">
                            <p class="label">Put together by hand</p>
                            <h2 class="section-head" id="collections">Collections</h2>
                            <p class="section-note">Grouped by the moment you are shopping for rather than by which shelf it sits on.</p>
                        </header>
                        <div class="triple-grid">
                            @for (collection of collections(); track collection.id) {
                                <app-collection-panel [collection]="collection" />
                            }
                        </div>
                    </section>
                }

                @if (quotedReviews().length) {
                    <section class="band" aria-labelledby="reviews">
                        <header class="band__head">
                            <p class="label">{{ reviewTally() }} reviews so far</p>
                            <h2 class="section-head" id="reviews">What buyers said</h2>
                            <p class="section-note">Only customers with a delivered order can leave one, and we publish the complaints too.</p>
                        </header>
                        <div class="triple-grid">
                            @for (entry of quotedReviews(); track entry.review.id) {
                                <app-review-note [entry]="entry" />
                            }
                        </div>
                    </section>
                }
            </main>

            <app-storefront-footer [categories]="categories()" [brands]="brands()" />
        </div>
    `,
    styles: `
        .page {
            min-height: 100vh;
            background: var(--counter);
            color: var(--ink);
            font-family: var(--body);
        }

        /* ---- Hero ---- */

        /* .hero, .hero__eyebrow, .hero__statement and .hero__index are in landing.css:
           they set above-the-fold geometry and must ship in the blocking sheet. */

        /* Three lines are reserved because the fallback face sets this copy to
           three and Instrument Sans to two; without the reservation the swap
           drags the stats and the call to action up with it. */
        .hero__sub {
            margin: 0 0 1.25rem;
            max-width: 44ch;
            min-height: calc(3 * 1.55 * 1.0625rem);
            font-size: 1.0625rem;
            line-height: 1.55;
            color: var(--muted);
        }

        /* Two lines' worth is reserved so the live counts cannot shift the page
           when they land, at the width where they wrap onto a second line. */
        .hero__stats {
            display: flex;
            flex-wrap: wrap;
            gap: 0.5rem;
            align-items: baseline;
            min-height: 3rem;
            margin: 0 0 1.75rem;
            font-family: var(--utility);
            font-size: 0.8125rem;
            line-height: 1.4;
            font-variant-numeric: tabular-nums;
            color: var(--ink);
        }

        .hero__dot {
            color: var(--rule);
        }

        /* ---- Sections ---- */

        .band {
            max-width: var(--measure);
            margin: 0 auto;
            padding: clamp(2.5rem, 6vw, 4rem) clamp(1rem, 4vw, 2rem);
            border-top: 2px solid var(--ink);
        }

        .band__head {
            display: flex;
            flex-direction: column;
            gap: 0.5rem;
            margin-bottom: 1.75rem;
        }

        .band__head .label {
            margin: 0;
        }

        .lead-grid,
        .triple-grid,
        .split {
            display: grid;
            gap: 1rem;
            grid-template-columns: repeat(2, minmax(0, 1fr));
        }

        .lead-grid__lead,
        .split__figure,
        .split__rows {
            grid-column: span 2;
        }

        @media (min-width: 768px) {
            .triple-grid {
                grid-template-columns: repeat(3, minmax(0, 1fr));
            }
        }

        @media (min-width: 992px) {
            .hero {
                display: grid;
                grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
                column-gap: 3rem;
                /* Top-aligned deliberately: bottom-aligning turns the display
                   font's swap-in into a shift of the whole headline (CLS 0.14). */
                align-items: start;
            }

            .hero__aside {
                padding-top: 0.75rem;
            }

            .hero__index {
                grid-column: span 2;
            }

            .lead-grid {
                grid-template-columns: repeat(4, minmax(0, 1fr));
            }

            .lead-grid__lead {
                grid-column: span 2;
                grid-row: span 2;
            }

            /* New arrivals: one figure anchoring a list, rather than a second
               grid of cards after the best sellers. */
            .split {
                grid-template-columns: minmax(0, 1fr) minmax(0, 2fr);
                gap: 2rem;
                align-items: start;
            }

            .split__figure,
            .split__rows {
                grid-column: auto;
            }
        }
    `
})
export class Home implements OnInit {
    private readonly catalog = inject(CatalogService);
    private readonly reviews = inject(ReviewService);
    private readonly cart = inject(CartService);
    private readonly seo = inject(SeoService);

    readonly categories = signal<CategoryResponse[]>([]);
    readonly indexGroups = signal<IndexGroup[]>([]);
    readonly quotedReviews = signal<ReviewOnProduct[]>([]);
    private readonly homepage = signal<HomepageResponse | null>(null);

    readonly bestSellers = computed(() => this.homepage()?.bestSellers.slice(0, BEST_SELLER_SLOTS) ?? []);
    readonly newArrivals = computed(() => this.homepage()?.newArrivals ?? []);
    readonly collections = computed(() => this.homepage()?.collections.filter((c) => c.products.length > 0) ?? []);

    private readonly allProducts = computed(() => this.indexGroups().flatMap((group) => group.products));
    readonly productCount = computed(() => this.allProducts().length);
    readonly brands = computed(() => [...new Set(this.allProducts().map((p) => p.brand))].sort());
    readonly reviewTally = computed(() => this.allProducts().reduce((total, p) => total + p.ratingCount, 0));

    private readonly prices = computed(() =>
        this.allProducts()
            .map((product) => product.minPrice)
            .filter((price): price is number => price != null)
    );
    readonly priceFloor = computed(() => (this.prices().length ? Math.min(...this.prices()) : null));
    readonly priceCeiling = computed(() => (this.prices().length ? Math.max(...this.prices()) : null));

    ngOnInit(): void {
        this.seo.setPage({
            title: 'Sakai Store — everything the shop sells, in one list',
            description: 'Forty products across electronics, fashion, home, sports and beauty — all under our own house brands. Browse the full index, see what is moving fastest, and read reviews from verified buyers.',
            canonicalPath: '/shop'
        });

        this.cart.load();
        this.catalog.homepage().subscribe((data) => this.homepage.set(data));
        this.loadIndex();
    }

    /**
     * A product summary carries no category, so the index is assembled from one
     * browse per category. That also makes the category counts on the page
     * genuinely the server's, rather than something the client inferred.
     */
    private loadIndex(): void {
        this.catalog
            .categories()
            .pipe(
                switchMap((categories) => {
                    this.categories.set(categories);
                    if (!categories.length) {
                        return of([] as IndexGroup[]);
                    }
                    return forkJoin(categories.map((category) => this.catalog.browse({ categorySlug: category.slug, size: 100, sort: 'name,asc' }).pipe(map((page) => ({ category, products: page.content })))));
                })
            )
            .subscribe((groups) => {
                this.indexGroups.set(groups.filter((group) => group.products.length > 0));
                this.loadReviews();
            });
    }

    /**
     * Quotes one review each from the most-reviewed products. There is no
     * store-wide review feed on the API, so the page asks for the reviews of
     * specific products it already knows about.
     */
    private loadReviews(): void {
        const mostReviewed = this.allProducts()
            .filter((product) => product.ratingCount > 0)
            .sort((a, b) => b.ratingCount - a.ratingCount || b.ratingAverage - a.ratingAverage)
            .slice(0, QUOTED_PRODUCTS);
        if (!mostReviewed.length) {
            return;
        }

        forkJoin(mostReviewed.map((product: ProductSummary) => this.reviews.listForProduct(product.id, 0, 1).pipe(map((page) => (page.content.length ? { product, review: page.content[0] } : null))))).subscribe((entries) =>
            this.quotedReviews.set(entries.filter((entry): entry is ReviewOnProduct => entry !== null))
        );
    }
}
