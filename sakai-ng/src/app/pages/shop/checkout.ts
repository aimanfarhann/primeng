import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { AuthService } from '@/app/core/auth/auth.service';
import { CartService } from '@/app/core/cart/cart.service';
import { AddressInput, CheckoutService, CheckoutSummary, ShippingOption } from '@/app/core/checkout/checkout.service';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';

@Component({
    selector: 'app-checkout',
    standalone: true,
    imports: [FormsModule, RouterModule, ButtonModule, InputTextModule, SelectModule, PricePipe],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
                <a routerLink="/shop/cart" class="text-muted-color hover:text-primary"><i class="pi pi-arrow-left"></i> Back to cart</a>
            </header>

            <div class="max-w-6xl mx-auto p-6 grid grid-cols-1 lg:grid-cols-3 gap-6">
                <div class="lg:col-span-2 flex flex-col gap-6">
                    <div class="card">
                        <h2 class="text-lg font-semibold mb-4">Shipping address</h2>
                        <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
                            <input pInputText placeholder="Recipient name" [(ngModel)]="address.recipientName" />
                            <input pInputText placeholder="Phone" [(ngModel)]="address.phone" />
                            <input pInputText placeholder="Address line 1" class="md:col-span-2" [(ngModel)]="address.line1" />
                            <input pInputText placeholder="Address line 2 (optional)" class="md:col-span-2" [(ngModel)]="address.line2" />
                            <input pInputText placeholder="City" [(ngModel)]="address.city" />
                            <input pInputText placeholder="State" [(ngModel)]="address.state" />
                            <input pInputText placeholder="Postcode" [(ngModel)]="address.postcode" />
                            <input pInputText placeholder="Country" [(ngModel)]="address.country" />
                            @if (!auth.isAuthenticated()) {
                                <input pInputText placeholder="Email (for order updates)" class="md:col-span-2" [(ngModel)]="customerEmail" />
                            }
                        </div>
                    </div>

                    <div class="card">
                        <h2 class="text-lg font-semibold mb-4">Shipping</h2>
                        <label class="block text-sm font-medium mb-1">Region</label>
                        <p-select [options]="regions" [(ngModel)]="region" (onChange)="refresh()" optionLabel="label" optionValue="value" appendTo="body" styleClass="w-full mb-4"></p-select>
                        @if (options().length) {
                            <div class="flex flex-col gap-2">
                                @for (opt of options(); track opt.id) {
                                    <label class="flex items-center justify-between p-3 rounded-border border cursor-pointer" [class.border-primary]="shippingRateId === opt.id">
                                        <span><input type="radio" name="ship" [value]="opt.id" [(ngModel)]="shippingRateId" (ngModelChange)="refresh()" class="mr-2" />{{ opt.name }} · {{ opt.estimatedDays }} days</span>
                                        <span class="font-medium">{{ opt.price | price }}</span>
                                    </label>
                                }
                            </div>
                        }
                    </div>

                    <div class="card">
                        <h2 class="text-lg font-semibold mb-4">Coupon</h2>
                        <div class="flex gap-2">
                            <input pInputText placeholder="Coupon code (e.g. WELCOME10)" [(ngModel)]="couponCode" class="flex-1" />
                            <p-button label="Apply" [outlined]="true" (onClick)="refresh()" />
                        </div>
                        @if (summary()?.appliedCoupon) {
                            <div class="text-green-600 dark:text-green-400 mt-2"><i class="pi pi-check"></i> {{ summary()?.appliedCoupon }} applied</div>
                        }
                    </div>
                </div>

                <div class="card h-fit sticky top-6">
                    <h2 class="text-lg font-semibold mb-4">Order summary</h2>
                    @if (summary(); as s) {
                        <div class="flex justify-between py-1"><span>Subtotal</span><span>{{ s.subtotal | price }}</span></div>
                        <div class="flex justify-between py-1"><span>Discount</span><span>−{{ s.discountTotal | price }}</span></div>
                        <div class="flex justify-between py-1"><span>Shipping</span><span>{{ s.shippingTotal | price }}</span></div>
                        <div class="flex justify-between py-1"><span>Tax (6%)</span><span>{{ s.taxTotal | price }}</span></div>
                        <div class="flex justify-between py-2 mt-2 border-t border-surface-200 dark:border-surface-800 text-lg font-bold"><span>Total</span><span class="text-primary">{{ s.grandTotal | price }}</span></div>
                    } @else {
                        <div class="text-muted-color">Enter a region to see totals.</div>
                    }
                    @if (errorMessage()) {
                        <div class="text-red-600 dark:text-red-400 text-sm mt-3">{{ errorMessage() }}</div>
                    }
                    <p-button label="Place order & pay" icon="pi pi-lock" styleClass="w-full mt-4" [loading]="placing()" [disabled]="!summary()" (onClick)="place()" />
                </div>
            </div>
        </div>
    `
})
export class Checkout implements OnInit {
    private readonly checkout = inject(CheckoutService);
    private readonly cart = inject(CartService);
    private readonly router = inject(Router);
    private readonly seo = inject(SeoService);
    readonly auth = inject(AuthService);

    readonly options = signal<ShippingOption[]>([]);
    readonly summary = signal<CheckoutSummary | null>(null);
    readonly placing = signal(false);
    readonly errorMessage = signal<string | null>(null);

    address: AddressInput = { recipientName: '', phone: '', line1: '', line2: '', city: '', state: '', postcode: '', country: 'Malaysia' };
    customerEmail = '';
    region = 'WEST_MY';
    shippingRateId: string | undefined;
    couponCode = '';

    readonly regions = [
        { label: 'West Malaysia', value: 'WEST_MY' },
        { label: 'East Malaysia', value: 'EAST_MY' }
    ];

    ngOnInit(): void {
        this.seo.setPage({
            title: 'Checkout — Sakai Store',
            description: 'Enter your shipping details and pay securely to place your Sakai Store order.',
            canonicalPath: '/shop/checkout'
        });
        this.cart.load();
        this.refresh();
    }

    refresh(): void {
        this.errorMessage.set(null);
        this.checkout.shippingOptions(this.region).subscribe((options) => {
            this.options.set(options);
            if (!this.shippingRateId && options.length) {
                this.shippingRateId = options[0].id;
            }
            this.checkout.preview(this.region, this.couponCode || undefined, this.shippingRateId).subscribe({
                next: (summary) => this.summary.set(summary),
                error: (err) => {
                    this.summary.set(null);
                    this.errorMessage.set(err?.error?.detail ?? 'Could not compute totals.');
                }
            });
        });
    }

    place(): void {
        this.errorMessage.set(null);
        this.placing.set(true);
        this.checkout.placeOrder({
            shippingAddress: this.address,
            region: this.region,
            shippingRateId: this.shippingRateId,
            couponCode: this.couponCode || undefined,
            customerEmail: this.auth.isAuthenticated() ? undefined : this.customerEmail
        }).subscribe({
            next: (order) => {
                this.cart.load();
                if (order.paymentRedirectUrl) {
                    window.location.href = order.paymentRedirectUrl; // to the (mock) hosted gateway
                } else {
                    this.router.navigate(['/shop/order', order.orderNumber]);
                }
            },
            error: (err) => {
                this.placing.set(false);
                this.errorMessage.set(err?.error?.detail ?? 'Could not place the order. Please check your details.');
            }
        });
    }
}
