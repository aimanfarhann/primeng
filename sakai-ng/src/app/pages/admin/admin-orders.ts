import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TimelineModule } from 'primeng/timeline';
import { OrderAdminDetail, OrderAdminService, OrderAdminSummary } from '@/app/core/admin/order-admin.service';
import { PricePipe } from '@/app/shared/price.pipe';
import { saveBlob } from '@/app/shared/download';

@Component({
    selector: 'app-admin-orders',
    standalone: true,
    imports: [FormsModule, ButtonModule, CheckboxModule, DialogModule, InputTextModule, SelectModule, TableModule, TagModule, TimelineModule, PricePipe],
    template: `
        <div class="card">
            <div class="flex items-center justify-between mb-4">
                <h2 class="text-xl font-semibold m-0">Orders</h2>
                <p-select [options]="statusFilters" [(ngModel)]="statusFilter" (onChange)="reload()" placeholder="All statuses" [showClear]="true" appendTo="body"></p-select>
            </div>

            <p-table [value]="orders()" [lazy]="true" (onLazyLoad)="load($event)" [paginator]="true" [rows]="rows"
                     [totalRecords]="totalRecords()" [loading]="loading()" dataKey="orderNumber">
                <ng-template #header>
                    <tr><th>Order</th><th>Customer</th><th>Total</th><th>Status</th><th style="width:6rem"></th></tr>
                </ng-template>
                <ng-template #body let-order>
                    <tr>
                        <td class="font-mono">{{ order.orderNumber }}</td>
                        <td>{{ order.customerEmail }}</td>
                        <td>{{ order.grandTotal | price }}</td>
                        <td><p-tag [value]="order.status" [severity]="severity(order.status)" /></td>
                        <td><p-button icon="pi pi-eye" [text]="true" (onClick)="open(order)" /></td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="5" class="text-center text-muted-color py-8">No orders.</td></tr></ng-template>
            </p-table>
        </div>

        <p-dialog [(visible)]="dialogVisible" [modal]="true" [style]="{ width: '52rem' }" [header]="'Order ' + (detail()?.orderNumber ?? '')">
            @if (detail(); as d) {
                <div class="grid grid-cols-1 md:grid-cols-2 gap-4 mb-4">
                    <div>
                        <div class="text-sm text-muted-color">Customer</div><div class="mb-2">{{ d.customerEmail }}</div>
                        <div class="text-sm text-muted-color">Status</div>
                        <div class="mb-2"><p-tag [value]="d.status" [severity]="severity(d.status)" /> <span class="text-muted-color text-sm ml-2">payment: {{ d.paymentStatus }}</span></div>
                    </div>
                    <div class="text-right">
                        <div class="flex justify-between"><span class="text-muted-color">Subtotal</span><span>{{ d.subtotal | price }}</span></div>
                        <div class="flex justify-between"><span class="text-muted-color">Discount</span><span>−{{ d.discountTotal | price }}</span></div>
                        <div class="flex justify-between"><span class="text-muted-color">Shipping</span><span>{{ d.shippingTotal | price }}</span></div>
                        <div class="flex justify-between"><span class="text-muted-color">Tax</span><span>{{ d.taxTotal | price }}</span></div>
                        <div class="flex justify-between font-bold mt-1"><span>Total</span><span class="text-primary">{{ d.grandTotal | price }}</span></div>
                    </div>
                </div>

                <div class="mb-4">
                    <div class="text-sm font-medium mb-2">Items</div>
                    @for (item of d.items; track item.sku) {
                        <div class="flex justify-between py-1 text-sm border-b border-surface-100 dark:border-surface-800">
                            <span>{{ item.quantity }} × {{ item.productName }} <span class="text-muted-color">({{ item.sku }})</span></span>
                            <span>{{ item.lineTotal | price }}</span>
                        </div>
                    }
                </div>

                <div class="flex flex-wrap items-end gap-2 mb-4 p-3 rounded-border bg-surface-50 dark:bg-surface-800">
                    <div>
                        <label class="block text-xs text-muted-color mb-1">Transition to</label>
                        <p-select [options]="d.allowedTransitions" [(ngModel)]="targetStatus" placeholder="Select" appendTo="body" [disabled]="!d.allowedTransitions.length"></p-select>
                    </div>
                    @if (targetStatus === 'SHIPPED') {
                        <div>
                            <label class="block text-xs text-muted-color mb-1">Carrier</label>
                            <input pInputText [(ngModel)]="carrier" placeholder="e.g. PosLaju" />
                        </div>
                        <div>
                            <label class="block text-xs text-muted-color mb-1">Tracking #</label>
                            <input pInputText [(ngModel)]="trackingNumber" placeholder="Tracking number" />
                        </div>
                    }
                    <p-button label="Apply" icon="pi pi-arrow-right" [disabled]="!targetStatus || (targetStatus === 'SHIPPED' && (!carrier || !trackingNumber))" [loading]="working()" (onClick)="applyTransition()" />
                    @if (d.allowedTransitions.includes('REFUNDED') && d.paymentStatus === 'PAID') {
                        <p-button label="Refund" icon="pi pi-undo" severity="danger" [outlined]="true" [loading]="working()" (onClick)="openRefund()" />
                    }
                    <p-button label="Invoice" icon="pi pi-file-pdf" severity="secondary" [outlined]="true" (onClick)="downloadInvoice(d)" />
                </div>

                @if (d.carrier || d.trackingNumber) {
                    <div class="text-sm mb-4 p-3 rounded-border bg-surface-50 dark:bg-surface-800">
                        <i class="pi pi-truck mr-2"></i><span class="font-medium">Shipment:</span>
                        {{ d.carrier }} · <span class="font-mono">{{ d.trackingNumber }}</span>
                    </div>
                }

                <div class="text-sm font-medium mb-2">Timeline</div>
                <p-timeline [value]="d.history" styleClass="text-sm">
                    <ng-template #content let-event>
                        <div class="font-medium">{{ event.toStatus }}</div>
                        <div class="text-muted-color text-xs">{{ event.changedBy }}{{ event.reason ? ' · ' + event.reason : '' }}</div>
                    </ng-template>
                </p-timeline>
            }
        </p-dialog>

        <p-dialog [(visible)]="refundDialogVisible" [modal]="true" [style]="{ width: '30rem' }" header="Refund order">
            <div class="flex flex-col gap-3">
                <div class="flex items-center gap-2">
                    <p-checkbox [(ngModel)]="refundRestock" binary inputId="restock" />
                    <label for="restock">Return items to inventory</label>
                </div>
                <div>
                    <label class="block text-sm mb-1">Reason</label>
                    <input pInputText class="w-full" [(ngModel)]="refundReason" placeholder="e.g. customer changed mind" />
                </div>
                <p class="text-xs text-muted-color m-0">
                    Payment and order status are both marked REFUNDED. When ticked, the ordered
                    quantity of every line is returned to on-hand with a RETURN movement in the audit trail.
                </p>
            </div>
            <ng-template #footer>
                <p-button label="Cancel" [text]="true" (onClick)="refundDialogVisible = false" />
                <p-button label="Confirm refund" icon="pi pi-undo" severity="danger" [loading]="working()" (onClick)="confirmRefund()" />
            </ng-template>
        </p-dialog>
    `
})
export class AdminOrders {
    private readonly orderAdmin = inject(OrderAdminService);
    private readonly messages = inject(MessageService);

    readonly orders = signal<OrderAdminSummary[]>([]);
    readonly totalRecords = signal(0);
    readonly loading = signal(false);
    readonly working = signal(false);
    readonly detail = signal<OrderAdminDetail | null>(null);

    readonly rows = 10;
    dialogVisible = false;
    refundDialogVisible = false;
    refundRestock = false;
    refundReason = '';
    statusFilter: string | null = null;
    targetStatus: string | null = null;
    carrier = '';
    trackingNumber = '';
    private currentPage = 0;

    readonly statusFilters = ['CREATED', 'AWAITING_PAYMENT', 'PAID', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'REFUNDED', 'PAYMENT_FAILED'];

    load(event: TableLazyLoadEvent): void {
        this.currentPage = Math.floor((event.first ?? 0) / (event.rows ?? this.rows));
        this.loading.set(true);
        this.orderAdmin.list(this.currentPage, event.rows ?? this.rows, this.statusFilter ?? undefined).subscribe({
            next: (page) => {
                this.orders.set(page.content);
                this.totalRecords.set(page.totalElements);
                this.loading.set(false);
            },
            error: () => this.loading.set(false)
        });
    }

    reload(): void {
        this.load({ first: 0, rows: this.rows });
    }

    open(order: OrderAdminSummary): void {
        this.targetStatus = null;
        this.orderAdmin.detail(order.orderNumber).subscribe((detail) => {
            this.detail.set(detail);
            this.dialogVisible = true;
        });
    }

    applyTransition(): void {
        const detail = this.detail();
        if (!detail || !this.targetStatus) {
            return;
        }
        this.working.set(true);
        this.orderAdmin
            .transition(detail.orderNumber, this.targetStatus, undefined, this.carrier || undefined, this.trackingNumber || undefined)
            .subscribe({
                next: (updated) => {
                    this.detail.set(updated);
                    this.targetStatus = null;
                    this.carrier = '';
                    this.trackingNumber = '';
                    this.working.set(false);
                    this.messages.add({ severity: 'success', summary: 'Order updated', detail: 'Status is now ' + updated.status });
                    this.reload();
                },
                error: () => this.working.set(false) // 409/400 toast shown by the global error interceptor
            });
    }

    openRefund(): void {
        this.refundRestock = false;
        this.refundReason = '';
        this.refundDialogVisible = true;
    }

    downloadInvoice(detail: OrderAdminDetail): void {
        this.orderAdmin.invoicePdf(detail.orderNumber).subscribe({
            next: (blob) => saveBlob(blob, `INV-${detail.orderNumber}.pdf`),
            error: () => this.messages.add({ severity: 'error', summary: 'Could not generate the invoice' })
        });
    }

    confirmRefund(): void {
        const detail = this.detail();
        if (!detail) {
            return;
        }
        this.working.set(true);
        this.orderAdmin.refund(detail.orderNumber, this.refundRestock, this.refundReason).subscribe({
            next: (updated) => {
                this.detail.set(updated);
                this.working.set(false);
                this.refundDialogVisible = false;
                const restocked = this.refundRestock ? ' Items returned to inventory.' : '';
                this.messages.add({ severity: 'success', summary: 'Refunded', detail: 'Order and payment marked REFUNDED.' + restocked });
                this.reload();
            },
            error: () => this.working.set(false)
        });
    }

    severity(status: string): 'success' | 'info' | 'warn' | 'danger' | 'secondary' {
        switch (status) {
            case 'PAID':
            case 'DELIVERED':
                return 'success';
            case 'PROCESSING':
            case 'SHIPPED':
                return 'info';
            case 'CANCELLED':
            case 'REFUNDED':
            case 'PAYMENT_FAILED':
                return 'danger';
            default:
                return 'warn';
        }
    }
}
