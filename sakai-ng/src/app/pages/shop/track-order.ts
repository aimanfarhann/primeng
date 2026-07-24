import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { TagModule } from 'primeng/tag';
import { CheckoutService, OrderResponse } from '@/app/core/checkout/checkout.service';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';

/**
 * Public "Track my order" page. Looks up an order by number + email (guest-safe;
 * a mismatch returns 404 and is shown as "not found" without revealing which
 * field was wrong).
 */
@Component({
    selector: 'app-track-order',
    standalone: true,
    imports: [FormsModule, RouterModule, ButtonModule, InputTextModule, TagModule, PricePipe],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
            </header>

            <div class="max-w-2xl mx-auto p-6">
                <div class="card">
                    <h1 class="text-xl font-semibold mb-1">Track my order</h1>
                    <p class="text-muted-color text-sm mb-4">Enter your order number and the email used at checkout.</p>
                    <div class="flex flex-col sm:flex-row gap-3 sm:items-end">
                        <div class="flex-1">
                            <label class="block text-xs text-muted-color mb-1">Order number</label>
                            <input pInputText class="w-full" [(ngModel)]="orderNumber" placeholder="ORD-20260101-0001" />
                        </div>
                        <div class="flex-1">
                            <label class="block text-xs text-muted-color mb-1">Email</label>
                            <input pInputText class="w-full" [(ngModel)]="email" placeholder="you@example.com" />
                        </div>
                        <p-button label="Find order" icon="pi pi-search" [loading]="loading()" [disabled]="!orderNumber || !email" (onClick)="find()" />
                    </div>

                    @if (notFound()) {
                        <div class="mt-4 text-sm text-red-500">
                            <i class="pi pi-exclamation-circle mr-1"></i> No order matches that number and email.
                        </div>
                    }
                </div>

                @if (order(); as o) {
                    <div class="card">
                        <div class="flex items-center justify-between mb-3">
                            <h2 class="text-lg font-semibold m-0">Order {{ o.orderNumber }}</h2>
                            <p-tag [value]="o.status" />
                        </div>
                        @if (o.carrier || o.trackingNumber) {
                            <div class="text-sm mb-3 p-3 rounded-border bg-surface-50 dark:bg-surface-800">
                                <i class="pi pi-truck mr-2"></i><span class="font-medium">Shipment:</span>
                                {{ o.carrier }} · <span class="font-mono">{{ o.trackingNumber }}</span>
                            </div>
                        }
                        @for (item of o.items; track item.sku) {
                            <div class="flex justify-between py-1 text-sm border-b border-surface-100 dark:border-surface-800">
                                <span>{{ item.quantity }} × {{ item.productName }}</span>
                                <span>{{ item.lineTotal | price }}</span>
                            </div>
                        }
                        <div class="flex justify-between mt-3 font-semibold">
                            <span>Total</span><span>{{ o.grandTotal | price }}</span>
                        </div>
                    </div>
                }
            </div>
        </div>
    `
})
export class TrackOrder {
    private readonly checkout = inject(CheckoutService);
    private readonly route = inject(ActivatedRoute);
    private readonly seo = inject(SeoService);

    orderNumber = '';
    email = '';
    readonly order = signal<OrderResponse | null>(null);
    readonly notFound = signal(false);
    readonly loading = signal(false);

    constructor() {
        this.seo.setPage({
            title: 'Track your order — Sakai Store',
            description: 'Look up your Sakai Store order status and shipment tracking by order number and email.',
            canonicalPath: '/shop/track'
        });
        const fromLink = this.route.snapshot.queryParamMap.get('order');
        if (fromLink) {
            this.orderNumber = fromLink;
        }
    }

    find(): void {
        if (!this.orderNumber || !this.email) {
            return;
        }
        this.loading.set(true);
        this.notFound.set(false);
        this.order.set(null);
        this.checkout.lookupOrder(this.orderNumber.trim(), this.email.trim()).subscribe({
            next: (o) => {
                this.order.set(o);
                this.loading.set(false);
            },
            error: () => {
                this.notFound.set(true);
                this.loading.set(false);
            }
        });
    }
}
