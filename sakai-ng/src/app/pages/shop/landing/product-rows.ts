import { Component, input } from '@angular/core';
import { RouterModule } from '@angular/router';
import { ProductSummary } from '@/app/core/catalog/catalog.models';
import { PricePipe } from '@/app/shared/price.pipe';

/**
 * Products as typographic rows — the page's core idiom, used by the hero index,
 * by new arrivals and inside collection panels.
 *
 * A row responds by interpolating the Archivo width and weight axes rather than
 * by moving. The row box is a fixed height with a tabular meta column, so a
 * glyph getting wider can never reflow the page.
 */
@Component({
    selector: 'app-product-rows',
    standalone: true,
    imports: [RouterModule, PricePipe],
    template: `
        <ul class="rows" [class.rows--compact]="compact()">
            @for (product of products(); track product.id; let i = $index) {
                <li class="row" [style.--i]="i">
                    <a class="row__link" [routerLink]="['/shop', product.slug]">
                        <span class="row__name" [class.row__name--settling]="settle()">{{ product.name }}</span>
                        <span class="row__meta">
                            @if (!compact()) {
                                <span class="row__brand">{{ product.brand }}</span>
                            }
                            <span class="row__price">{{ product.minPrice | price }}</span>
                        </span>
                    </a>
                </li>
            }
        </ul>
    `,
    styles: `
        .rows {
            margin: 0;
            padding: 0;
            list-style: none;
        }

        .row + .row {
            border-top: 2px solid var(--rule);
        }

        .row__link {
            display: grid;
            grid-template-columns: minmax(0, 1fr) auto;
            align-items: center;
            gap: 1rem;
            height: 52px;
            text-decoration: none;
            color: var(--ink);
        }

        .row__name {
            min-width: 0;
            overflow: hidden;
            white-space: nowrap;
            text-overflow: ellipsis;
            font-family: var(--display);
            font-size: clamp(1.0625rem, 2.4vw, 1.5rem);
            font-variation-settings:
                'wdth' 78,
                'wght' 500;
            letter-spacing: -0.01em;
            transition:
                font-variation-settings var(--speed) var(--ease),
                color var(--speed) var(--ease);
        }

        /* The one orchestrated moment: the inventory settling into place on load.
           Only the hero index opts in, so the page arrives once and stays still. */
        .row__name--settling {
            animation: settle 420ms var(--ease) backwards;
            animation-delay: calc(min(var(--i, 0), 14) * 22ms);
        }

        @keyframes settle {
            from {
                font-variation-settings:
                    'wdth' 62,
                    'wght' 200;
                opacity: 0.35;
            }
            to {
                font-variation-settings:
                    'wdth' 78,
                    'wght' 500;
                opacity: 1;
            }
        }

        .row__meta {
            display: flex;
            align-items: baseline;
            gap: 0.875rem;
            flex: none;
        }

        .row__brand {
            font-family: var(--body);
            font-size: 0.8125rem;
            font-weight: 500;
            color: var(--muted);
        }

        .row__price {
            font-family: var(--utility);
            font-size: 0.875rem;
            font-weight: 500;
            font-variant-numeric: tabular-nums;
            color: var(--ink);
        }

        .row__link:hover .row__name,
        .row__link:focus-visible .row__name {
            font-variation-settings:
                'wdth' 112,
                'wght' 750;
            color: var(--stamp);
        }

        .row__link:hover .row__price {
            color: var(--stamp);
        }

        .rows--compact .row__link {
            height: 40px;
        }

        .rows--compact .row__name {
            font-size: 0.9375rem;
            font-variation-settings:
                'wdth' 84,
                'wght' 500;
        }

        .rows--compact .row__price {
            font-size: 0.8125rem;
            color: var(--muted);
        }
    `
})
export class ProductRows {
    readonly products = input.required<ProductSummary[]>();

    /** Tighter rows without the brand column, for use inside a card. */
    readonly compact = input(false);

    /** Opt into the page-load cascade. Only the hero index should. */
    readonly settle = input(false);
}
