import { Component, output, inject, signal } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { MessageService } from 'primeng/api';
import { ImportReport, ProductAdminService } from '@/app/core/admin/product-admin.service';
import { saveBlob } from '@/app/shared/download';

/**
 * Product CSV import/export. Import always validates first (dry run) and shows a
 * per-row report; committing is a second, explicit click so nothing is written
 * by accident. Emits {@code imported} after a successful commit so the parent
 * can refresh its list.
 */
@Component({
    selector: 'app-admin-product-io',
    standalone: true,
    imports: [ButtonModule, DialogModule, TableModule, TagModule],
    template: `
        <div class="flex gap-2">
            <p-button label="Export CSV" icon="pi pi-download" severity="secondary" [outlined]="true" (onClick)="export()" />
            <p-button label="Import CSV" icon="pi pi-upload" severity="secondary" [outlined]="true" (onClick)="openImport()" />
        </div>

        <p-dialog [(visible)]="dialogVisible" [modal]="true" [style]="{ width: '48rem' }" header="Import products">
            <div class="flex flex-col gap-4">
                <div>
                    <input type="file" accept=".csv,text/csv" (change)="onFile($event)" />
                    <p class="text-xs text-muted-color mt-2 m-0">
                        One product per row, keyed by SKU. Required columns: sku, product_slug, product_name, price.
                        Optional: description, brand, category_slug, status, attributes (key=value;…),
                        compare_at_price, weight_grams, active, quantity_on_hand.
                    </p>
                </div>

                <div class="flex gap-2">
                    <p-button label="Validate (dry run)" icon="pi pi-check-circle" [disabled]="!file() || working()" [loading]="working()" (onClick)="run(true)" />
                    <p-button label="Import for real" icon="pi pi-database" severity="success" [disabled]="!file() || working()" [loading]="working()" (onClick)="run(false)" />
                </div>

                @if (report(); as r) {
                    <div class="flex flex-wrap gap-2 text-sm">
                        <p-tag [value]="(r.dryRun ? 'Dry run' : 'Committed')" [severity]="r.dryRun ? 'info' : 'success'" />
                        <p-tag [value]="r.totalRows + ' rows'" severity="secondary" />
                        <p-tag [value]="r.okRows + ' ok'" severity="success" />
                        @if (r.errorRows > 0) { <p-tag [value]="r.errorRows + ' errors'" severity="danger" /> }
                        @if (!r.dryRun) { <p-tag [value]="r.created + ' created · ' + r.updated + ' updated'" severity="info" /> }
                    </div>
                    <p-table [value]="r.rows" [paginator]="r.rows.length > 10" [rows]="10" styleClass="text-sm">
                        <ng-template #header><tr><th style="width:4rem">Line</th><th>SKU</th><th>Result</th><th>Message</th></tr></ng-template>
                        <ng-template #body let-row>
                            <tr>
                                <td>{{ row.line }}</td>
                                <td class="font-mono">{{ row.sku }}</td>
                                <td><p-tag [value]="row.action" [severity]="row.action === 'ERROR' ? 'danger' : 'success'" /></td>
                                <td>{{ row.message }}</td>
                            </tr>
                        </ng-template>
                    </p-table>
                }
            </div>
        </p-dialog>
    `
})
export class AdminProductIo {
    private readonly service = inject(ProductAdminService);
    private readonly messages = inject(MessageService);

    readonly imported = output<void>();

    readonly dialogVisible = signal(false);
    readonly working = signal(false);
    readonly report = signal<ImportReport | null>(null);
    readonly file = signal<File | null>(null);

    openImport(): void {
        this.file.set(null);
        this.report.set(null);
        this.dialogVisible.set(true);
    }

    onFile(event: Event): void {
        const input = event.target as HTMLInputElement;
        this.file.set(input.files && input.files.length ? input.files[0] : null);
        this.report.set(null);
    }

    run(dryRun: boolean): void {
        const file = this.file();
        if (!file) {
            return;
        }
        this.working.set(true);
        this.service.importCsv(file, dryRun).subscribe({
            next: (report) => {
                this.report.set(report);
                this.working.set(false);
                if (!dryRun) {
                    this.messages.add({
                        severity: report.errorRows > 0 ? 'warn' : 'success',
                        summary: 'Import complete',
                        detail: `${report.created} created, ${report.updated} updated, ${report.errorRows} errors`
                    });
                    this.imported.emit();
                }
            },
            error: () => {
                this.working.set(false);
                this.messages.add({ severity: 'error', summary: 'Import failed', detail: 'Check the file header and format.' });
            }
        });
    }

    export(): void {
        this.service.exportCsv().subscribe({
            next: (blob) => saveBlob(blob, 'products.csv'),
            error: () => this.messages.add({ severity: 'error', summary: 'Export failed' })
        });
    }
}
