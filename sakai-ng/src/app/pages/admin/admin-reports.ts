import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { ReportService, SalesReport } from '@/app/core/admin/report.service';
import { InventoryAdminService, LowStockRow } from '@/app/core/admin/inventory-admin.service';
import { PricePipe } from '@/app/shared/price.pipe';
import { saveBlob } from '@/app/shared/download';

/**
 * Sales analytics: revenue / orders / units / AOV by day, best sellers, revenue
 * by category, plus a low-stock watchlist. The daily breakdown can be exported
 * as CSV.
 */
@Component({
    selector: 'app-admin-reports',
    standalone: true,
    imports: [FormsModule, ButtonModule, TableModule, TagModule, PricePipe],
    template: `
        <div class="card">
            <div class="flex flex-wrap items-end justify-between gap-4 mb-6">
                <div>
                    <h2 class="text-xl font-semibold mb-1">Sales report</h2>
                    <p class="text-muted-color m-0">Net revenue is gross paid revenue minus refunds.</p>
                </div>
                <div class="flex items-end gap-3">
                    <label class="flex flex-col text-sm">From<input type="date" [(ngModel)]="from" class="p-inputtext mt-1" /></label>
                    <label class="flex flex-col text-sm">To<input type="date" [(ngModel)]="to" class="p-inputtext mt-1" /></label>
                    <p-button label="Apply" icon="pi pi-search" (onClick)="load()" [loading]="loading()" />
                    <p-button label="CSV" icon="pi pi-download" severity="secondary" [outlined]="true" (onClick)="downloadCsv()" />
                </div>
            </div>

            @if (report(); as r) {
                <div class="grid grid-cols-12 gap-4 mb-6">
                    <div class="col-span-6 md:col-span-2"><div class="border border-surface rounded p-4"><span class="block text-muted-color text-sm mb-1">Gross</span><span class="font-semibold text-lg">{{ r.grossRevenue | price }}</span></div></div>
                    <div class="col-span-6 md:col-span-2"><div class="border border-surface rounded p-4"><span class="block text-muted-color text-sm mb-1">Refunds</span><span class="font-semibold text-lg">{{ r.refunds | price }}</span></div></div>
                    <div class="col-span-6 md:col-span-2"><div class="border border-surface rounded p-4"><span class="block text-muted-color text-sm mb-1">Net</span><span class="font-semibold text-lg text-primary">{{ r.netRevenue | price }}</span></div></div>
                    <div class="col-span-6 md:col-span-2"><div class="border border-surface rounded p-4"><span class="block text-muted-color text-sm mb-1">Orders</span><span class="font-semibold text-lg">{{ r.orders }}</span></div></div>
                    <div class="col-span-6 md:col-span-2"><div class="border border-surface rounded p-4"><span class="block text-muted-color text-sm mb-1">Units</span><span class="font-semibold text-lg">{{ r.units }}</span></div></div>
                    <div class="col-span-6 md:col-span-2"><div class="border border-surface rounded p-4"><span class="block text-muted-color text-sm mb-1">AOV</span><span class="font-semibold text-lg">{{ r.averageOrderValue | price }}</span></div></div>
                </div>

                <h3 class="font-semibold mb-2">By day</h3>
                <p-table [value]="r.daily" [paginator]="r.daily.length > 15" [rows]="15" styleClass="mb-8">
                    <ng-template #header>
                        <tr><th>Date</th><th class="text-right">Gross</th><th class="text-right">Refunds</th><th class="text-right">Net</th><th class="text-right">Orders</th><th class="text-right">Units</th><th class="text-right">AOV</th></tr>
                    </ng-template>
                    <ng-template #body let-row>
                        <tr>
                            <td>{{ row.date }}</td>
                            <td class="text-right">{{ row.grossRevenue | price }}</td>
                            <td class="text-right">{{ row.refunds | price }}</td>
                            <td class="text-right">{{ row.netRevenue | price }}</td>
                            <td class="text-right">{{ row.orders }}</td>
                            <td class="text-right">{{ row.units }}</td>
                            <td class="text-right">{{ row.averageOrderValue | price }}</td>
                        </tr>
                    </ng-template>
                    <ng-template #emptymessage><tr><td colspan="7" class="text-center text-muted-color py-8">No sales in this range.</td></tr></ng-template>
                </p-table>

                <div class="grid grid-cols-12 gap-8">
                    <div class="col-span-12 xl:col-span-6">
                        <h3 class="font-semibold mb-2">Top products</h3>
                        <p-table [value]="r.topProducts">
                            <ng-template #header><tr><th>Product</th><th>SKU</th><th class="text-right">Units</th><th class="text-right">Revenue</th></tr></ng-template>
                            <ng-template #body let-row>
                                <tr><td>{{ row.productName }}</td><td class="font-mono text-sm">{{ row.sku }}</td><td class="text-right">{{ row.units }}</td><td class="text-right">{{ row.revenue | price }}</td></tr>
                            </ng-template>
                            <ng-template #emptymessage><tr><td colspan="4" class="text-center text-muted-color py-6">No data.</td></tr></ng-template>
                        </p-table>
                    </div>
                    <div class="col-span-12 xl:col-span-6">
                        <h3 class="font-semibold mb-2">Revenue by category</h3>
                        <p-table [value]="r.byCategory">
                            <ng-template #header><tr><th>Category</th><th class="text-right">Units</th><th class="text-right">Revenue</th></tr></ng-template>
                            <ng-template #body let-row>
                                <tr><td>{{ row.category }}</td><td class="text-right">{{ row.units }}</td><td class="text-right">{{ row.revenue | price }}</td></tr>
                            </ng-template>
                            <ng-template #emptymessage><tr><td colspan="3" class="text-center text-muted-color py-6">No data.</td></tr></ng-template>
                        </p-table>
                    </div>
                </div>
            }
        </div>

        <div class="card">
            <h2 class="text-xl font-semibold mb-4">Low stock</h2>
            <p-table [value]="lowStock()">
                <ng-template #header><tr><th>SKU</th><th>Product</th><th class="text-right">Available</th><th class="text-right">Threshold</th></tr></ng-template>
                <ng-template #body let-row>
                    <tr>
                        <td class="font-mono text-sm">{{ row.sku }}</td>
                        <td>{{ row.productName }}</td>
                        <td class="text-right"><p-tag [value]="row.available" [severity]="row.available > 0 ? 'warn' : 'danger'" /></td>
                        <td class="text-right">{{ row.threshold }}</td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="4" class="text-center text-muted-color py-8">Everything is well stocked.</td></tr></ng-template>
            </p-table>
        </div>
    `
})
export class AdminReports implements OnInit {
    private readonly reports = inject(ReportService);
    private readonly inventory = inject(InventoryAdminService);
    private readonly messages = inject(MessageService);

    readonly report = signal<SalesReport | null>(null);
    readonly lowStock = signal<LowStockRow[]>([]);
    readonly loading = signal(false);

    from = this.isoDaysAgo(29);
    to = this.isoDaysAgo(0);

    ngOnInit(): void {
        this.load();
        this.inventory.lowStock().subscribe({ next: (rows) => this.lowStock.set(rows) });
    }

    load(): void {
        this.loading.set(true);
        this.reports.sales(this.from, this.to).subscribe({
            next: (data) => { this.report.set(data); this.loading.set(false); },
            error: () => this.loading.set(false)
        });
    }

    downloadCsv(): void {
        this.reports.salesCsv(this.from, this.to).subscribe({
            next: (blob) => saveBlob(blob, `sales-${this.from}-to-${this.to}.csv`),
            error: () => this.messages.add({ severity: 'error', summary: 'Export failed' })
        });
    }

    private isoDaysAgo(days: number): string {
        const date = new Date();
        date.setDate(date.getDate() - days);
        return date.toISOString().slice(0, 10);
    }
}
