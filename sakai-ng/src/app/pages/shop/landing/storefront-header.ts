import { Component, computed, inject } from '@angular/core';
import { RouterModule } from '@angular/router';
import { CartService } from '@/app/core/cart/cart.service';
import { ProductSearch } from './product-search';

/** The storefront's sticky header: wordmark, product search, wishlist and cart. */
@Component({
    selector: 'app-storefront-header',
    standalone: true,
    imports: [RouterModule, ProductSearch],
    template: `
        <header class="bar">
            <a routerLink="/shop" class="wordmark" aria-label="Sakai Store, home">
                <span class="wordmark__name">SAKAI</span>
                <span class="wordmark__kind label">Store</span>
            </a>

            <app-product-search />

            <nav class="tools" aria-label="Your shopping">
                <a routerLink="/shop/wishlist" class="tool" aria-label="Wishlist">
                    <i class="pi pi-heart" aria-hidden="true"></i>
                </a>
                <a routerLink="/shop/cart" class="tool" [attr.aria-label]="cartLabel()">
                    <i class="pi pi-shopping-cart" aria-hidden="true"></i>
                    @if (cart.itemCount() > 0) {
                        <span class="tool__count">{{ cart.itemCount() }}</span>
                    }
                </a>
            </nav>
        </header>
    `,
    styles: `
        .bar {
            position: sticky;
            top: 0;
            z-index: 20;
            display: flex;
            align-items: center;
            gap: clamp(0.5rem, 2vw, 1rem);
            padding: 0.75rem clamp(0.75rem, 4vw, 2rem);
            background: var(--receipt);
            border-bottom: 2px solid var(--ink);
        }

        .wordmark {
            display: flex;
            align-items: baseline;
            gap: 0.5rem;
            text-decoration: none;
            flex: none;
        }

        .wordmark__name {
            font-family: var(--display);
            font-size: 1.25rem;
            font-variation-settings:
                'wdth' 112,
                'wght' 800;
            line-height: 1.4;
            letter-spacing: 0.02em;
            color: var(--ink);
        }

        .wordmark__kind {
            display: none;
        }

        .tools {
            display: flex;
            align-items: center;
            gap: 0.25rem;
            flex: none;
        }

        .tool {
            position: relative;
            display: grid;
            place-items: center;
            width: 44px;
            height: 44px;
            border-radius: var(--radius);
            color: var(--ink);
            text-decoration: none;
            transition: background var(--speed) var(--ease);
        }

        .tool:hover {
            background: var(--counter);
        }

        .tool__count {
            position: absolute;
            top: 4px;
            right: 2px;
            min-width: 18px;
            padding: 0 4px;
            border-radius: 9px;
            background: var(--stamp);
            color: var(--receipt);
            font-family: var(--utility);
            font-size: 0.625rem;
            line-height: 18px;
            text-align: center;
        }

        @media (min-width: 576px) {
            .wordmark__kind {
                display: inline;
            }
        }
    `
})
export class StorefrontHeader {
    readonly cart = inject(CartService);

    readonly cartLabel = computed(() => `Cart, ${this.cart.itemCount()} item${this.cart.itemCount() === 1 ? '' : 's'}`);
}
