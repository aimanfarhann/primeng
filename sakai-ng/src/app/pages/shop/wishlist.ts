import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterModule } from '@angular/router';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { CartService } from '@/app/core/cart/cart.service';
import { RecoveryService, WishlistItem } from '@/app/core/recovery/recovery.service';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';

/** Public storefront wishlist page. Server-side per user, so it survives logout/login. */
@Component({
    selector: 'app-wishlist',
    standalone: true,
    imports: [RouterModule, ButtonModule, TagModule, PricePipe],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
                <a routerLink="/shop"><p-button label="Continue shopping" [text]="true" icon="pi pi-arrow-left" /></a>
            </header>

            <div class="max-w-4xl mx-auto p-6">
                <h1 class="text-2xl font-bold mb-4">My wishlist</h1>
                @if (items().length) {
                    @for (item of items(); track item.variantId) {
                        <div class="card flex items-center gap-4">
                            <div class="w-16 h-16 rounded-border overflow-hidden bg-surface-100 dark:bg-surface-800 flex items-center justify-center">
                                @if (item.primaryImageUrl) {
                                    <img [src]="item.primaryImageUrl" [alt]="item.productName" class="w-full h-full object-cover" />
                                } @else {
                                    <i class="pi pi-image text-muted-color"></i>
                                }
                            </div>
                            <div class="flex-1">
                                <a [routerLink]="['/shop', item.productSlug]" class="font-medium hover:text-primary">{{ item.productName }}</a>
                                <div class="text-primary font-semibold">{{ item.price | price }}</div>
                                @if (item.available > 0) {
                                    <p-tag value="In stock" severity="success" styleClass="text-xs" />
                                } @else {
                                    <p-tag value="Out of stock" severity="danger" styleClass="text-xs" />
                                }
                            </div>
                            <p-button label="Move to cart" icon="pi pi-shopping-cart" [disabled]="item.available === 0" (onClick)="moveToCart(item)" />
                            <p-button icon="pi pi-trash" [text]="true" severity="danger" (onClick)="remove(item)" />
                        </div>
                    }
                } @else {
                    <div class="card text-center py-16 text-muted-color">
                        Your wishlist is empty. <a routerLink="/shop" class="text-primary">Browse products</a>.
                    </div>
                }
            </div>
        </div>
    `
})
export class Wishlist implements OnInit {
    private readonly recovery = inject(RecoveryService);
    private readonly cart = inject(CartService);
    private readonly messages = inject(MessageService);
    private readonly seo = inject(SeoService);

    readonly items = signal<WishlistItem[]>([]);

    ngOnInit(): void {
        this.seo.setPage({
            title: 'Your wishlist — Sakai Store',
            description: 'The items you saved for later at Sakai Store. Move them to your cart when you are ready.',
            canonicalPath: '/shop/wishlist'
        });
        this.load();
    }

    remove(item: WishlistItem): void {
        this.recovery.removeFromWishlist(item.variantId).subscribe(() => this.load());
    }

    moveToCart(item: WishlistItem): void {
        this.cart.addItem(item.variantId, 1).subscribe(() => {
            this.recovery.removeFromWishlist(item.variantId).subscribe(() => this.load());
            this.messages.add({ severity: 'success', summary: 'Added to cart', detail: item.productName });
        });
    }

    private load(): void {
        this.recovery.wishlist().subscribe((items) => this.items.set(items));
    }
}
