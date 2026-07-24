import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { SelectModule } from 'primeng/select';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TimelineModule } from 'primeng/timeline';
import { AdminReturnSummary, ReturnResponse, ReturnsService } from '@/app/core/returns/returns.service';
import { PricePipe } from '@/app/shared/price.pipe';

@Component({
    selector: 'app-admin-returns',
    standalone: true,
    imports: [FormsModule, ButtonModule, DialogModule, SelectModule, TableModule, TagModule, TimelineModule, PricePipe],
    template: `
        <div class="card">
            <div class="flex items-center justify-between mb-4">
                <h2 class="text-xl font-semibold m-0">Returns</h2>
                <p-select [options]="statuses" [(ngModel)]="statusFilter" (onChange)="reload()" placeholder="All statuses" [showClear]="true" appendTo="body"></p-select>
            </div>
            <p-table [value]="returns()" [lazy]="true" (onLazyLoad)="load($event)" [paginator]="true" [rows]="pageSize"
                     [totalRecords]="total()" [loading]="loading()" dataKey="id">
                <ng-template #header><tr><th>Order</th><th>Customer</th><th>Reason</th><th>Status</th><th style="width:6rem"></th></tr></ng-template>
                <ng-template #body let-r>
                    <tr>
                        <td class="font-mono">{{ r.orderNumber }}</td>
                        <td>{{ r.customerEmail }}</td>
                        <td>{{ r.reason }}</td>
                        <td><p-tag [value]="r.status" [severity]="severity(r.status)" /></td>
                        <td><p-button icon="pi pi-eye" [text]="true" (onClick)="open(r)" /></td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="5" class="text-center text-muted-color py-8">No returns.</td></tr></ng-template>
            </p-table>
        </div>

        <p-dialog [(visible)]="dialogVisible" [modal]="true" [style]="{ width: '38rem' }" header="Return">
            @if (detail(); as d) {
                <div class="flex items-center justify-between mb-3">
                    <div><span class="font-mono">{{ d.orderNumber }}</span> · {{ d.reason }}</div>
                    <p-tag [value]="d.status" [severity]="severity(d.status)" />
                </div>
                @if (d.customerNote) { <p class="text-sm text-muted-color mb-2">"{{ d.customerNote }}"</p> }
                <div class="text-sm font-medium mb-1">Items</div>
                @for (item of d.items; track item.orderItemId) {
                    <div class="flex justify-between text-sm py-1 border-b border-surface-100 dark:border-surface-800">
                        <span>{{ item.quantity }} × {{ item.productName }} <span class="text-muted-color">({{ item.sku }})</span></span>
                        <span>{{ item.unitPrice | price }}</span>
                    </div>
                }
                @if (d.refundAmount != null) {
                    <div class="flex justify-between mt-2 font-semibold"><span>Refunded</span><span>{{ d.refundAmount | price }}</span></div>
                }

                <div class="flex flex-wrap gap-2 my-4 p-3 rounded-border bg-surface-50 dark:bg-surface-800">
                    @if (d.allowedTransitions.includes('APPROVED')) { <p-button label="Approve" severity="success" [loading]="working()" (onClick)="act('approve')" /> }
                    @if (d.allowedTransitions.includes('REJECTED')) { <p-button label="Reject" severity="danger" [outlined]="true" [loading]="working()" (onClick)="act('reject')" /> }
                    @if (d.allowedTransitions.includes('RECEIVED')) { <p-button label="Mark received" icon="pi pi-box" [loading]="working()" (onClick)="act('receive')" /> }
                    @if (d.allowedTransitions.includes('REFUNDED')) { <p-button label="Refund" icon="pi pi-undo" severity="danger" [loading]="working()" (onClick)="act('refund')" /> }
                </div>

                <div class="text-sm font-medium mb-2">Timeline</div>
                <p-timeline [value]="d.history" styleClass="text-sm">
                    <ng-template #content let-event>
                        <div class="font-medium">{{ event.toStatus }}</div>
                        <div class="text-muted-color text-xs">{{ event.changedBy }}{{ event.note ? ' · ' + event.note : '' }}</div>
                    </ng-template>
                </p-timeline>
            }
        </p-dialog>
    `
})
export class AdminReturns implements OnInit {
    private readonly returnsApi = inject(ReturnsService);
    private readonly messages = inject(MessageService);

    readonly returns = signal<AdminReturnSummary[]>([]);
    readonly total = signal(0);
    readonly loading = signal(false);
    readonly working = signal(false);
    readonly detail = signal<ReturnResponse | null>(null);

    readonly pageSize = 20;
    dialogVisible = false;
    statusFilter: string | null = null;
    readonly statuses = ['REQUESTED', 'APPROVED', 'REJECTED', 'RECEIVED', 'REFUNDED', 'CANCELLED'];
    private page = 0;

    ngOnInit(): void {
        // p-table fires onLazyLoad on init.
    }

    load(event: TableLazyLoadEvent): void {
        this.page = Math.floor((event.first ?? 0) / this.pageSize);
        this.fetch();
    }

    reload(): void {
        this.page = 0;
        this.fetch();
    }

    private fetch(): void {
        this.loading.set(true);
        this.returnsApi.adminList(this.statusFilter ?? undefined, this.page, this.pageSize).subscribe({
            next: (p) => { this.returns.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
            error: () => this.loading.set(false)
        });
    }

    open(r: AdminReturnSummary): void {
        this.returnsApi.adminDetail(r.id).subscribe((d) => {
            this.detail.set(d);
            this.dialogVisible = true;
        });
    }

    act(action: 'approve' | 'reject' | 'receive' | 'refund'): void {
        const d = this.detail();
        if (!d) {
            return;
        }
        this.working.set(true);
        this.returnsApi.action(d.id, action).subscribe({
            next: (updated) => {
                this.detail.set(updated);
                this.working.set(false);
                this.messages.add({ severity: 'success', summary: 'Return updated', detail: 'Status is now ' + updated.status });
                this.fetch();
            },
            error: () => this.working.set(false)
        });
    }

    severity(status: string): 'success' | 'info' | 'warn' | 'danger' | 'secondary' {
        switch (status) {
            case 'REFUNDED':
            case 'RECEIVED':
                return 'success';
            case 'APPROVED':
                return 'info';
            case 'REJECTED':
            case 'CANCELLED':
                return 'danger';
            default:
                return 'warn';
        }
    }
}
