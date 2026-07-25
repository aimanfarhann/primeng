import { Component, input } from '@angular/core';
import { RouterModule } from '@angular/router';
import { CategoryResponse } from '@/app/core/catalog/catalog.models';

/**
 * The closing band: the page's second primary call to action and a footer built
 * from the shop's own taxonomy — the real categories and the real house-brand
 * list — rather than a column of unrelated links.
 */
@Component({
    selector: 'app-storefront-footer',
    standalone: true,
    imports: [RouterModule],
    template: `
        <footer class="band on-ink">
            <div class="band__inner">
                <section class="close">
                    <h2 class="close__line">Start with the list.</h2>
                    <p class="close__note">Everything is in stock, priced in ringgit and shipped as one parcel where it fits in one.</p>
                    <a class="cta cta--invert" routerLink="/shop/products">
                        Browse all products
                        <span class="cta__arrow" aria-hidden="true">&rarr;</span>
                    </a>
                </section>

                <nav class="directory" aria-label="Storefront">
                    <section class="directory__group">
                        <h3 class="directory__head label">Categories</h3>
                        <ul class="directory__list">
                            @for (category of categories(); track category.id) {
                                <li>
                                    <a class="directory__link" routerLink="/shop/products" [queryParams]="{ categorySlug: category.slug }">
                                        {{ category.name }}
                                    </a>
                                </li>
                            }
                        </ul>
                    </section>

                    <section class="directory__group">
                        <h3 class="directory__head label">Your account</h3>
                        <ul class="directory__list">
                            <li><a class="directory__link" routerLink="/shop/cart">Cart</a></li>
                            <li><a class="directory__link" routerLink="/shop/wishlist">Wishlist</a></li>
                            <li><a class="directory__link" routerLink="/shop/orders">Orders</a></li>
                            <li><a class="directory__link" routerLink="/shop/track">Track a parcel</a></li>
                        </ul>
                    </section>

                    <section class="directory__group directory__group--wide">
                        <h3 class="directory__head label">House brands ({{ brands().length }})</h3>
                        <ul class="directory__list directory__list--inline">
                            @for (brand of brands(); track brand) {
                                <li>
                                    <a class="directory__link" routerLink="/shop/products" [queryParams]="{ q: brand }">
                                        {{ brand }}
                                    </a>
                                </li>
                            }
                        </ul>
                    </section>
                </nav>

                <p class="colophon">Sakai Store — every brand on this page is our own.</p>
            </div>
        </footer>
    `,
    styles: `
        .band {
            background: var(--ink);
            color: var(--receipt);
        }

        .band__inner {
            max-width: var(--measure);
            margin: 0 auto;
            padding: clamp(3rem, 8vw, 5.5rem) clamp(1rem, 4vw, 2rem) 2.5rem;
        }

        .close__line {
            margin: 0 0 0.75rem;
            color: var(--receipt); /* the app theme colours bare headings; this band sets its own */
            font-family: var(--display);
            font-size: clamp(2.25rem, 7vw, 4.5rem);
            font-variation-settings:
                'wdth' 104,
                'wght' 800;
            letter-spacing: -0.035em;
            line-height: 0.95;
        }

        .close__note {
            margin: 0 0 1.75rem;
            max-width: 42ch;
            font-family: var(--body);
            font-size: 1rem;
            line-height: 1.6;
            color: #c8ccc2;
        }

        .directory {
            display: grid;
            grid-template-columns: 1fr;
            gap: 2rem;
            margin-top: clamp(3rem, 7vw, 4.5rem);
            padding-top: 2rem;
            border-top: 2px solid #3a3e44;
        }

        .directory__head {
            margin: 0 0 0.75rem;
            color: #9aa094;
        }

        .directory__list {
            margin: 0;
            padding: 0;
            list-style: none;
            display: flex;
            flex-direction: column;
            gap: 0.375rem;
        }

        .directory__list--inline {
            flex-direction: row;
            flex-wrap: wrap;
            gap: 0.375rem 1rem;
        }

        .directory__link {
            font-family: var(--body);
            font-size: 0.9375rem;
            line-height: 1.5;
            color: var(--receipt);
            text-decoration: none;
            border-bottom: 1px solid transparent;
        }

        .directory__link:hover {
            border-bottom-color: var(--receipt);
        }

        .colophon {
            margin: 2.5rem 0 0;
            font-family: var(--utility);
            font-size: 0.75rem;
            line-height: 1.4;
            letter-spacing: 0.04em;
            color: #9aa094;
        }

        @media (min-width: 768px) {
            .directory {
                grid-template-columns: repeat(4, 1fr);
            }

            .directory__group--wide {
                grid-column: span 2;
            }
        }
    `
})
export class StorefrontFooter {
    readonly categories = input.required<CategoryResponse[]>();
    readonly brands = input.required<string[]>();
}
