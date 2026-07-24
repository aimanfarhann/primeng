import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { CheckoutService, OrderStatus } from '@/app/core/checkout/checkout.service';

@Component({
    selector: 'app-order-confirmation',
    standalone: true,
    imports: [RouterModule, ButtonModule, TagModule],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
            </header>
            <div class="max-w-2xl mx-auto p-6">
                <div class="card text-center py-12">
                    @if (status(); as s) {
                        @if (s.orderStatus === 'PAID') {
                            <i class="pi pi-check-circle text-6xl text-green-500 mb-4 block"></i>
                            <h1 class="text-2xl font-bold mb-2">Thank you! Your order is paid.</h1>
                        } @else if (s.orderStatus === 'PAYMENT_FAILED') {
                            <i class="pi pi-times-circle text-6xl text-red-500 mb-4 block"></i>
                            <h1 class="text-2xl font-bold mb-2">Payment failed</h1>
                        } @else {
                            <i class="pi pi-clock text-6xl text-orange-500 mb-4 block"></i>
                            <h1 class="text-2xl font-bold mb-2">Awaiting payment…</h1>
                        }
                        <p class="text-muted-color mb-2">Order <b>{{ s.orderNumber }}</b></p>
                        <p-tag [value]="s.orderStatus" [severity]="severity(s.orderStatus)" styleClass="mb-6" />
                        <div class="mt-6">
                            <a routerLink="/shop"><p-button label="Continue shopping" icon="pi pi-shopping-bag" /></a>
                        </div>
                    } @else {
                        <i class="pi pi-spin pi-spinner text-4xl text-muted-color"></i>
                        <p class="text-muted-color mt-3">Loading your order…</p>
                    }
                </div>
            </div>
        </div>
    `
})
export class OrderConfirmation implements OnInit, OnDestroy {
    private readonly checkout = inject(CheckoutService);
    private readonly route = inject(ActivatedRoute);

    readonly status = signal<OrderStatus | null>(null);
    private pollHandle?: ReturnType<typeof setInterval>;
    private attempts = 0;

    ngOnInit(): void {
        const orderNumber = this.route.snapshot.paramMap.get('orderNumber') ?? '';
        this.poll(orderNumber);
        // Poll a few times so the page reflects the webhook once it lands.
        this.pollHandle = setInterval(() => {
            if (++this.attempts > 8 || this.status()?.orderStatus === 'PAID' || this.status()?.orderStatus === 'PAYMENT_FAILED') {
                clearInterval(this.pollHandle);
                return;
            }
            this.poll(orderNumber);
        }, 1500);
    }

    ngOnDestroy(): void {
        if (this.pollHandle) {
            clearInterval(this.pollHandle);
        }
    }

    private poll(orderNumber: string): void {
        this.checkout.status(orderNumber).subscribe({ next: (s) => this.status.set(s), error: () => undefined });
    }

    severity(status: string): 'success' | 'danger' | 'warn' {
        return status === 'PAID' ? 'success' : status === 'PAYMENT_FAILED' ? 'danger' : 'warn';
    }
}
