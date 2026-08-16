import { Component, input } from '@angular/core';
import { CollectionResponse } from '@/app/core/catalog/catalog.models';
import { ProductRows } from './product-rows';

/**
 * A merchandising collection as an editorial surface: its hero image, its
 * description, and its membership listed out.
 *
 * The membership is listed rather than linked to a collection page because
 * there is no storefront route for one — `/api/collections/{slug}` exists on
 * the server but nothing on the client consumes it (noted in docs/DESIGN-NOTES.md).
 * Listing the products keeps the collection genuinely browsable today, and it
 * repeats the index idiom the page is built on.
 */
@Component({
    selector: 'app-collection-panel',
    standalone: true,
    imports: [ProductRows],
    template: `
        <article class="surface panel">
            @if (collection().heroImage) {
                <div class="panel__frame">
                    <img class="panel__image" [src]="collection().heroImage" [alt]="'The ' + collection().name + ' collection'" width="600" height="400" loading="lazy" decoding="async" />
                </div>
            }
            <h3 class="panel__name">{{ collection().name }}</h3>
            @if (collection().description) {
                <p class="panel__note">{{ collection().description }}</p>
            }
            <p class="panel__count label">{{ collection().products.length }} items</p>
            <app-product-rows [products]="collection().products" [compact]="true" />
        </article>
    `,
    styles: `
        .panel {
            padding: 0.75rem;
        }

        .panel__frame {
            aspect-ratio: 3 / 2;
            overflow: hidden;
            border-radius: 2px;
            background: var(--counter);
            margin-bottom: 0.875rem;
        }

        .panel__image {
            width: 100%;
            height: 100%;
            object-fit: cover;
            display: block;
            filter: grayscale(1);
        }

        .panel__name {
            margin: 0 0 0.5rem;
            font-family: var(--display);
            font-size: clamp(1.375rem, 2.2vw, 1.75rem);
            font-variation-settings:
                'wdth' 96,
                'wght' 700;
            letter-spacing: -0.02em;
            line-height: 1.05;
            color: var(--ink);
        }

        .panel__note {
            margin: 0 0 0.875rem;
            font-family: var(--body);
            font-size: 0.9375rem;
            line-height: 1.55;
            color: var(--muted);
        }

        .panel__count {
            margin: 0 0 0.25rem;
            padding-bottom: 0.375rem;
            border-bottom: 2px solid var(--ink);
        }
    `
})
export class CollectionPanel {
    readonly collection = input.required<CollectionResponse>();
}
