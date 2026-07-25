import { Component, input } from '@angular/core';
import { CategoryResponse, ProductSummary } from '@/app/core/catalog/catalog.models';
import { ProductRows } from './product-rows';

/** One category's slice of the index: the heading and everything filed under it. */
export interface IndexGroup {
    category: CategoryResponse;
    products: ProductSummary[];
}

/**
 * The signature element: every product the shop sells, set as a typographic
 * index and grouped by category. It is the page's argument — that the whole
 * shelf fits on one screen and can be read rather than browsed.
 */
@Component({
    selector: 'app-product-index',
    standalone: true,
    imports: [ProductRows],
    template: `
        <div class="index">
            @for (group of groups(); track group.category.id) {
                <section class="group" [attr.aria-labelledby]="'index-' + group.category.slug">
                    <h3 class="group__head" [id]="'index-' + group.category.slug">
                        <span class="group__name">{{ group.category.name }}</span>
                        <span class="group__count label">{{ group.products.length }} items</span>
                    </h3>
                    <app-product-rows [products]="group.products" [settle]="true" />
                </section>
            } @empty {
                <ul class="pending" aria-hidden="true">
                    @for (placeholder of placeholders; track placeholder) {
                        <li class="pending__row"></li>
                    }
                </ul>
            }
        </div>
    `,
    styles: `
        .index {
            columns: 1;
            column-gap: 3rem;
        }

        .group {
            break-inside: avoid-column;
            margin-bottom: 1.75rem;
        }

        .group__head {
            display: flex;
            align-items: baseline;
            justify-content: space-between;
            gap: 1rem;
            margin: 0 0 0.25rem;
            padding-bottom: 0.375rem;
            border-bottom: 2px solid var(--ink);
        }

        .group__name {
            font-family: var(--display);
            font-size: 0.875rem;
            font-variation-settings:
                'wdth' 108,
                'wght' 700;
            line-height: 1.4;
            letter-spacing: 0.1em;
            text-transform: uppercase;
            color: var(--ink);
        }

        /* Skeleton in the shape of what arrives: same rows, same 52px rhythm. */
        .pending {
            margin: 0;
            padding: 0;
            list-style: none;
        }

        .pending__row {
            height: 52px;
            background: linear-gradient(90deg, var(--counter) 0 62%, transparent 62%);
            opacity: 0.55;
        }

        .pending__row + .pending__row {
            border-top: 2px solid var(--rule);
        }

        @media (min-width: 992px) {
            .index {
                columns: 2;
            }
        }
    `
})
export class ProductIndex {
    readonly groups = input.required<IndexGroup[]>();

    /** Twelve skeleton rows — roughly what fills the panel before data lands. */
    readonly placeholders = Array.from({ length: 12 }, (_, i) => i);
}
