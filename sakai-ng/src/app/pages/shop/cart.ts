import { Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputNumberModule } from 'primeng/inputnumber';
import { CartService } from '@/app/core/cart/cart.service';
import { CartItemResponse } from '@/app/core/cart/cart.models';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';

@Component({
    selector: 'app-cart',
    standalone: true,
    imports: [FormsModule, RouterModule, ButtonModule, InputNumberModule, PricePipe],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
                <a routerLink="/shop" class="text-muted-color hover:text-primary"><i class="pi pi-arrow-left"></i> Continue shopping</a>
            </header>

            <div class="max-w-5xl mx-auto p-6">
                <h1 class="text-2xl font-bold mb-6">Your cart</h1>

                @if (cart.cart(); as c) {
                    @if (c.items.length === 0) {
                        <div class="card text-center py-16 text-muted-color">
                            <i class="pi pi-shopping-cart text-4xl mb-3 block"></i>
                            Your cart is empty. <a routerLink="/shop" class="text-primary">Browse products</a>
                        </div>
                    } @else {
                        <div class="card">
                            @for (item of c.items; track item.id) {
                                <div class="flex items-center gap-4 py-4 border-b border-surface-200 dark:border-surface-800 last:border-0">
                                    <div class="w-20 h-20 rounded-border overflow-hidden bg-surface-100 dark:bg-surface-800 flex items-center justify-center shrink-0">
                                        @if (item.imageUrl) {
                                            <img [src]="item.imageUrl" [alt]="item.productName" class="w-full h-full object-cover" />
                                        } @else {
                                            <i class="pi pi-image text-2xl text-muted-color"></i>
                                        }
                                    </div>
                                    <div class="flex-1 min-w-0">
                                        <a [routerLink]="['/shop', item.productSlug]" class="font-medium hover:text-primary block">{{ item.productName }}</a>
                                        <span class="text-sm text-muted-color">{{ attrLabel(item) }}</span>
                                        <div class="text-sm text-muted-color">{{ item.unitPrice | price }} each</div>
                                    </div>
                                    <p-inputnumber [ngModel]="item.quantity" [min]="1" [max]="item.available" [showButtons]="true" buttonLayout="horizontal" [step]="1" (ngModelChange)="changeQty(item, $event)" styleClass="w-32" />
                                    <div class="w-28 text-right font-semibold">{{ item.lineTotal | price }}</div>
                                    <p-button icon="pi pi-trash" [text]="true" severity="danger" (onClick)="remove(item)" />
                                </div>
                            }

                            <div class="flex items-center justify-between pt-6">
                                <span class="text-lg">Subtotal ({{ c.itemCount }} items)</span>
                                <span class="text-2xl font-bold text-primary">{{ c.subtotal | price }}</span>
                            </div>
                            <div class="flex justify-end mt-4">
                                <a routerLink="/shop/checkout"><p-button label="Proceed to checkout" icon="pi pi-arrow-right" iconPos="right" /></a>
                            </div>
                        </div>
                    }
                } @else {
                    <div class="card h-40 animate-pulse"></div>
                }
            </div>
        </div>
    `
})
export class Cart implements OnInit {
    readonly cart = inject(CartService);
    private readonly seo = inject(SeoService);

    ngOnInit(): void {
        this.seo.setPage({
            title: 'Your cart — Sakai Store',
            description: 'Review the items in your shopping cart and proceed to a secure checkout at Sakai Store.',
            canonicalPath: '/shop/cart'
        });
        this.cart.load();
    }

    attrLabel(item: CartItemResponse): string {
        return Object.entries(item.attributes ?? {}).map(([k, v]) => `${k}: ${v}`).join(', ');
    }

    changeQty(item: CartItemResponse, quantity: number): void {
        if (quantity && quantity !== item.quantity) {
            this.cart.updateItem(item.id, quantity).subscribe();
        }
    }

    remove(item: CartItemResponse): void {
        this.cart.removeItem(item.id).subscribe();
    }
}
