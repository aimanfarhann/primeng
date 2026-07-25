import { Component, inject, input, signal } from '@angular/core';
import { Router, RouterModule } from '@angular/router';
import { CartService } from '@/app/core/cart/cart.service';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { ProductSummary, VariantResponse } from '@/app/core/catalog/catalog.models';
import { PricePipe } from '@/app/shared/price.pipe';

type AddState = 'idle' | 'adding' | 'added' | 'needs-options' | 'failed';

/**
 * A merchandised product card. `lead` renders it as the anchor of a section;
 * the default renders a supporting item.
 *
 * Two things about this catalog shape the card. The photography is unrelated
 * stock, so it sits desaturated until the card is engaged with and the name
 * carries the identification instead. And a {@link ProductSummary} has no
 * variants, so "add to bag" resolves the product first: a single-variant
 * product goes straight into the cart, anything with a real choice to make
 * sends the shopper to the picker rather than guessing a colour for them.
 */
@Component({
    selector: 'app-product-figure',
    standalone: true,
    imports: [RouterModule, PricePipe],
    template: `
        <article class="surface figure" [class.figure--lead]="lead()">
            <a class="figure__link" [routerLink]="['/shop', product().slug]">
                <p class="figure__brand label">{{ product().brand }}</p>
                <h3 class="figure__name">{{ product().name }}</h3>
                <div class="figure__frame">
                    @if (product().primaryImageUrl) {
                        <img class="figure__image" [src]="product().primaryImageUrl" [alt]="imageAlt()" [width]="lead() ? 640 : 320" [height]="lead() ? 640 : 320" loading="lazy" decoding="async" />
                    }
                </div>
            </a>

            <div class="figure__foot">
                <span class="price">{{ product().minPrice | price }}</span>
                @if (product().ratingCount > 0) {
                    <span class="figure__rating">
                        {{ product().ratingAverage.toFixed(1) }}
                        <span class="figure__dim">/5</span>
                        <span class="figure__dim">({{ product().ratingCount }})</span>
                    </span>
                }
            </div>

            <button class="add" type="button" [disabled]="state() === 'adding'" (click)="add()">
                {{ addLabel() }}
            </button>
            <p class="visually-hidden" role="status">{{ state() === 'idle' ? '' : addLabel() }}</p>
        </article>
    `,
    styles: `
        .figure {
            padding: 0.75rem;
            transition: border-color var(--speed) var(--ease);
        }

        .figure:hover,
        .figure:focus-within {
            border-color: var(--ink);
        }

        .figure__link {
            display: flex;
            flex-direction: column;
            flex: 1;
            min-height: 0;
            text-decoration: none;
            color: var(--ink);
        }

        .figure__frame {
            order: -1;
            aspect-ratio: 1;
            overflow: hidden;
            border-radius: 2px;
            background: var(--counter);
            margin-bottom: 0.75rem;
        }

        .figure__image {
            width: 100%;
            height: 100%;
            object-fit: cover;
            display: block;
            /* The catalog's photography is unrelated stock, so it stays
               desaturated and the name does the identifying. */
            filter: grayscale(1);
        }

        .figure__brand {
            margin: 0 0 0.25rem;
        }

        .figure__name {
            margin: 0;
            font-family: var(--display);
            font-size: 1rem;
            font-variation-settings:
                'wdth' 88,
                'wght' 600;
            line-height: 1.2;
            transition:
                font-variation-settings var(--speed) var(--ease),
                color var(--speed) var(--ease);
        }

        .figure:hover .figure__name {
            font-variation-settings:
                'wdth' 100,
                'wght' 700;
            color: var(--stamp);
        }

        .figure__foot {
            display: flex;
            align-items: baseline;
            justify-content: space-between;
            gap: 0.5rem;
            margin-top: auto;
            padding-top: 0.75rem;
        }

        .figure__rating {
            font-family: var(--utility);
            font-size: 0.8125rem;
            font-variant-numeric: tabular-nums;
            color: var(--ink);
        }

        .figure__dim {
            color: var(--muted);
        }

        .add {
            margin-top: 0.625rem;
            padding: 0.625rem 0.75rem;
            min-height: 44px;
            width: 100%;
            border: 2px solid var(--ink);
            border-radius: var(--radius);
            background: transparent;
            color: var(--ink);
            font-family: var(--display);
            font-size: 0.875rem;
            font-variation-settings:
                'wdth' 100,
                'wght' 650;
            cursor: pointer;
            transition:
                background var(--speed) var(--ease),
                opacity var(--speed) var(--ease);
            /* Present but recessive until the card is engaged with — never hidden,
               so it stays reachable by touch and by keyboard. */
            opacity: 0.55;
        }

        .figure:hover .add,
        .figure:focus-within .add,
        .add:focus-visible {
            opacity: 1;
        }

        .add:hover:not(:disabled) {
            background: var(--ink);
            color: var(--receipt);
        }

        .figure--lead .figure__name {
            font-size: clamp(1.5rem, 3vw, 2.5rem);
            font-variation-settings:
                'wdth' 96,
                'wght' 700;
            letter-spacing: -0.02em;
        }

        /* On the lead the photograph runs under the name, not over it. */
        .figure--lead .figure__frame {
            order: 0;
            aspect-ratio: 16 / 9;
            margin: 0.75rem 0 0;
        }

        .figure--lead .price {
            font-size: 1.125rem;
        }

        @media (hover: none) {
            .add {
                opacity: 1;
            }
        }

        /* Where the lead card spans two grid rows it is taller than its content;
           the image takes the slack so the card never opens a hole under the name. */
        @media (min-width: 992px) {
            .figure--lead .figure__frame {
                flex: 1;
                aspect-ratio: auto;
                min-height: 0;
            }

            .figure--lead .figure__link {
                flex: 1;
            }
        }
    `
})
export class ProductFigure {
    private readonly catalog = inject(CatalogService);
    private readonly cart = inject(CartService);
    private readonly router = inject(Router);

    readonly product = input.required<ProductSummary>();
    readonly lead = input(false);

    readonly state = signal<AddState>('idle');

    imageAlt(): string {
        return `${this.product().name} by ${this.product().brand}`;
    }

    addLabel(): string {
        switch (this.state()) {
            case 'adding':
                return 'Adding…';
            case 'added':
                return 'Added to bag';
            case 'needs-options':
                return 'Choose options';
            case 'failed':
                return 'Try again';
            default:
                return 'Add to bag';
        }
    }

    add(): void {
        if (this.state() === 'needs-options') {
            this.router.navigate(['/shop', this.product().slug]);
            return;
        }
        this.state.set('adding');
        this.catalog.getBySlug(this.product().slug).subscribe({
            next: (detail) => this.addResolved(detail.variants.filter((variant) => variant.active)),
            error: () => this.state.set('failed')
        });
    }

    private addResolved(sellable: VariantResponse[]): void {
        if (sellable.length !== 1) {
            this.state.set('needs-options');
            return;
        }
        this.cart.addItem(sellable[0].id, 1).subscribe({
            next: () => this.state.set('added'),
            error: () => this.state.set('failed')
        });
    }
}
