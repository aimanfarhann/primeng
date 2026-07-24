import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputNumberModule } from 'primeng/inputnumber';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TagModule } from 'primeng/tag';
import { TimelineModule } from 'primeng/timeline';
import { AuthService } from '@/app/core/auth/auth.service';
import { CheckoutService, OrderResponse } from '@/app/core/checkout/checkout.service';
import { CreateReturnRequest, ReturnResponse, ReturnsService } from '@/app/core/returns/returns.service';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';
import { saveBlob } from '@/app/shared/download';

/** Signed-in customer's orders + returns, with a "request return" flow for delivered orders. */
@Component({
    selector: 'app-my-orders',
    standalone: true,
    imports: [FormsModule, RouterModule, ButtonModule, DialogModule, InputNumberModule, InputTextModule, SelectModule, TagModule, TimelineModule, PricePipe],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
            </header>
            <div class="max-w-3xl mx-auto p-6">
                @if (!loggedIn()) {
                    <div class="card text-center py-16">Please <a routerLink="/auth/login" class="text-primary">sign in</a> to view your orders.</div>
                } @else {
                    <h1 class="text-2xl font-bold mb-4">My orders</h1>
                    @for (order of orders(); track order.orderNumber) {
                        <div class="card">
                            <div class="flex items-center justify-between">
                                <div>
                                    <span class="font-mono font-medium">{{ order.orderNumber }}</span>
                                    <p-tag [value]="order.status" styleClass="ml-2" />
                                </div>
                                <div class="flex items-center gap-3">
                                    <span class="font-semibold">{{ order.grandTotal | price }}</span>
                                    <p-button label="Invoice" icon="pi pi-file-pdf" size="small" [text]="true" (onClick)="downloadInvoice(order.orderNumber)" />
                                    @if (order.status === 'DELIVERED') {
                                        <p-button label="Request return" size="small" [outlined]="true" (onClick)="openReturn(order.orderNumber)" />
                                    }
                                </div>
                            </div>
                        </div>
                    } @empty {
                        <div class="card text-center text-muted-color py-8">No orders yet.</div>
                    }

                    <h2 class="text-xl font-semibold mt-8 mb-4">My returns</h2>
                    @for (ret of returns(); track ret.id) {
                        <div class="card">
                            <div class="flex items-center justify-between mb-2">
                                <span class="font-mono">{{ ret.orderNumber }} · {{ ret.reason }}</span>
                                <div class="flex items-center gap-2">
                                    <p-tag [value]="ret.status" />
                                    @if (ret.allowedTransitions.includes('CANCELLED')) {
                                        <p-button label="Cancel" size="small" [text]="true" severity="danger" (onClick)="cancel(ret)" />
                                    }
                                </div>
                            </div>
                            @if (ret.refundAmount != null) { <div class="text-sm">Refunded {{ ret.refundAmount | price }}</div> }
                            <p-timeline [value]="ret.history" layout="horizontal" styleClass="text-xs mt-2">
                                <ng-template #content let-e><span>{{ e.toStatus }}</span></ng-template>
                            </p-timeline>
                        </div>
                    } @empty {
                        <div class="card text-center text-muted-color py-6">No returns.</div>
                    }
                }
            </div>
        </div>

        <p-dialog [(visible)]="returnDialogVisible" [modal]="true" [style]="{ width: '34rem' }" header="Request a return">
            @if (returnOrder(); as o) {
                <div class="flex flex-col gap-3">
                    <div>
                        <label class="block text-sm mb-1">Reason</label>
                        <p-select class="w-full" [options]="reasons" [(ngModel)]="reason" appendTo="body" styleClass="w-full" />
                    </div>
                    <div class="text-sm font-medium">Items to return</div>
                    @for (item of o.items; track item.id) {
                        <div class="flex items-center justify-between gap-2">
                            <span class="text-sm flex-1">{{ item.productName }} <span class="text-muted-color">(ordered {{ item.quantity }})</span></span>
                            <p-inputnumber [(ngModel)]="returnQty[item.id]" [min]="0" [max]="item.quantity" [showButtons]="true" styleClass="w-28" />
                        </div>
                    }
                    <input pInputText class="w-full" [(ngModel)]="customerNote" placeholder="Note (optional)" />
                </div>
            }
            <ng-template #footer>
                <p-button label="Cancel" [text]="true" (onClick)="returnDialogVisible = false" />
                <p-button label="Submit return" icon="pi pi-check" [loading]="submitting()" [disabled]="!hasSelection()" (onClick)="submitReturn()" />
            </ng-template>
        </p-dialog>
    `
})
export class MyOrders implements OnInit {
    private readonly checkout = inject(CheckoutService);
    private readonly returnsApi = inject(ReturnsService);
    private readonly auth = inject(AuthService);
    private readonly messages = inject(MessageService);
    private readonly seo = inject(SeoService);

    readonly orders = signal<OrderResponse[]>([]);
    readonly returns = signal<ReturnResponse[]>([]);
    readonly returnOrder = signal<OrderResponse | null>(null);
    readonly submitting = signal(false);

    returnDialogVisible = false;
    reason = 'CHANGED_MIND';
    customerNote = '';
    returnQty: Record<string, number> = {};
    readonly reasons = ['DAMAGED', 'WRONG_ITEM', 'NOT_AS_DESCRIBED', 'CHANGED_MIND', 'OTHER'];

    loggedIn(): boolean {
        return this.auth.isAuthenticated();
    }

    ngOnInit(): void {
        this.seo.setPage({
            title: 'My orders — Sakai Store',
            description: 'View your Sakai Store order history, download invoices and request returns.',
            canonicalPath: '/shop/orders'
        });
        if (this.loggedIn()) {
            this.load();
        }
    }

    openReturn(orderNumber: string): void {
        this.checkout.myOrder(orderNumber).subscribe((order) => {
            this.returnOrder.set(order);
            this.returnQty = {};
            this.reason = 'CHANGED_MIND';
            this.customerNote = '';
            this.returnDialogVisible = true;
        });
    }

    downloadInvoice(orderNumber: string): void {
        this.checkout.myOrderInvoice(orderNumber).subscribe({
            next: (blob) => saveBlob(blob, `INV-${orderNumber}.pdf`),
            error: () => this.messages.add({ severity: 'error', summary: 'Could not download the invoice' })
        });
    }

    hasSelection(): boolean {
        return Object.values(this.returnQty).some((q) => q > 0);
    }

    submitReturn(): void {
        const order = this.returnOrder();
        if (!order) {
            return;
        }
        const items = order.items
            .filter((i) => (this.returnQty[i.id] ?? 0) > 0)
            .map((i) => ({ orderItemId: i.id, quantity: this.returnQty[i.id] }));
        const body: CreateReturnRequest = { reason: this.reason, customerNote: this.customerNote, items };
        this.submitting.set(true);
        this.returnsApi.request(order.orderNumber, body).subscribe({
            next: () => {
                this.submitting.set(false);
                this.returnDialogVisible = false;
                this.messages.add({ severity: 'success', summary: 'Return requested' });
                this.load();
            },
            error: () => this.submitting.set(false)
        });
    }

    cancel(ret: ReturnResponse): void {
        this.returnsApi.cancel(ret.id).subscribe(() => { this.messages.add({ severity: 'success', summary: 'Return cancelled' }); this.load(); });
    }

    private load(): void {
        this.checkout.myOrders(0, 20).subscribe((page) => this.orders.set(page.content));
        this.returnsApi.myReturns().subscribe((r) => this.returns.set(r));
    }
}
