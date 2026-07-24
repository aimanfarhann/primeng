import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { InputNumberModule } from 'primeng/inputnumber';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { InventoryAdminService, InventoryRow } from '@/app/core/admin/inventory-admin.service';

@Component({
    selector: 'app-admin-inventory',
    standalone: true,
    imports: [FormsModule, ButtonModule, InputNumberModule, TableModule, TagModule],
    template: `
        <div class="card">
            <h2 class="text-xl font-semibold mb-4">Inventory</h2>
            <p-table
                [value]="rows()"
                [lazy]="true"
                (onLazyLoad)="load($event)"
                [paginator]="true"
                [rows]="pageSize"
                [totalRecords]="total()"
                [loading]="loading()"
                dataKey="variantId"
            >
                <ng-template #header>
                    <tr><th>SKU</th><th>Product</th><th class="text-right">On hand</th><th class="text-right">Reserved</th><th class="text-right">Available</th><th style="width:16rem">Adjust</th></tr>
                </ng-template>
                <ng-template #body let-row>
                    <tr>
                        <td class="font-mono">{{ row.sku }}</td>
                        <td>{{ row.productName }}</td>
                        <td class="text-right">{{ row.onHand }}</td>
                        <td class="text-right">{{ row.reserved }}</td>
                        <td class="text-right"><p-tag [value]="row.available" [severity]="row.available > 0 ? 'success' : 'danger'" /></td>
                        <td>
                            <div class="flex items-center gap-2">
                                <p-inputnumber [(ngModel)]="deltas[row.variantId]" [showButtons]="true" [step]="1" styleClass="w-28" placeholder="±" />
                                <p-button icon="pi pi-check" [text]="true" [disabled]="!deltas[row.variantId]" (onClick)="apply(row)" />
                            </div>
                        </td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="6" class="text-center text-muted-color py-8">No variants.</td></tr></ng-template>
            </p-table>
        </div>
    `
})
export class AdminInventory implements OnInit {
    private readonly service = inject(InventoryAdminService);
    private readonly messages = inject(MessageService);

    readonly rows = signal<InventoryRow[]>([]);
    readonly total = signal(0);
    readonly loading = signal(false);
    readonly pageSize = 20;

    deltas: Record<string, number | null> = {};
    private page = 0;

    ngOnInit(): void {
        // p-table fires onLazyLoad on init; nothing to do here.
    }

    load(event: TableLazyLoadEvent): void {
        this.page = Math.floor((event.first ?? 0) / this.pageSize);
        this.fetch();
    }

    private fetch(): void {
        this.loading.set(true);
        this.service.list(this.page, this.pageSize).subscribe({
            next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
            error: () => this.loading.set(false)
        });
    }

    apply(row: InventoryRow): void {
        const delta = this.deltas[row.variantId];
        if (!delta) {
            return;
        }
        this.service.adjust(row.variantId, delta).subscribe({
            next: (updated) => {
                this.rows.update((list) => list.map((r) => (r.variantId === updated.variantId ? updated : r)));
                this.deltas[row.variantId] = null;
                this.messages.add({ severity: 'success', summary: 'Stock adjusted', detail: `${updated.sku}: on hand ${updated.onHand}` });
            }
        });
    }
}
