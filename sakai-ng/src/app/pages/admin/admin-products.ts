import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputNumberModule } from 'primeng/inputnumber';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TextareaModule } from 'primeng/textarea';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { CategoryResponse, ProductSummary, VariantResponse } from '@/app/core/catalog/catalog.models';
import { PricePipe } from '@/app/shared/price.pipe';
import { AdminProductIo } from './admin-product-io';

interface VariantRow {
    id?: string;
    sku: string;
    color: string;
    size: string;
    price: number;
    weightGrams: number;
}

@Component({
    selector: 'app-admin-products',
    standalone: true,
    imports: [FormsModule, ButtonModule, DialogModule, InputTextModule, InputNumberModule, SelectModule, TableModule, TagModule, TextareaModule, PricePipe, AdminProductIo],
    template: `
        <div class="card">
            <div class="flex flex-wrap items-center justify-between gap-3 mb-4">
                <h2 class="text-xl font-semibold m-0">Products</h2>
                <div class="flex items-center gap-2">
                    <app-admin-product-io (imported)="reload()" />
                    <p-button label="New Product" icon="pi pi-plus" (onClick)="openCreate()" />
                </div>
            </div>

            <p-table
                [value]="products()"
                [lazy]="true"
                (onLazyLoad)="load($event)"
                [paginator]="true"
                [rows]="rows"
                [totalRecords]="totalRecords()"
                [loading]="loading()"
                dataKey="id"
            >
                <ng-template #header>
                    <tr>
                        <th>Name</th>
                        <th>Brand</th>
                        <th>Price from</th>
                        <th>Status</th>
                        <th style="width: 8rem"></th>
                    </tr>
                </ng-template>
                <ng-template #body let-product>
                    <tr>
                        <td>{{ product.name }}</td>
                        <td>{{ product.brand }}</td>
                        <td>{{ product.minPrice | price }}</td>
                        <td><p-tag [value]="product.status" [severity]="statusSeverity(product.status)" /></td>
                        <td>
                            <p-button icon="pi pi-pencil" [text]="true" (onClick)="openEdit(product)" />
                            <p-button icon="pi pi-trash" [text]="true" severity="danger" (onClick)="remove(product)" />
                        </td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage>
                    <tr><td colspan="5" class="text-center text-muted-color py-8">No products yet.</td></tr>
                </ng-template>
            </p-table>
        </div>

        <p-dialog [(visible)]="dialogVisible" [modal]="true" [style]="{ width: '48rem' }" [header]="editingId() ? 'Edit product' : 'New product'">
            <div class="flex flex-col gap-4">
                <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                        <label class="block text-sm font-medium mb-1">Name</label>
                        <input pInputText class="w-full" [(ngModel)]="form.name" />
                    </div>
                    <div>
                        <label class="block text-sm font-medium mb-1">Brand</label>
                        <input pInputText class="w-full" [(ngModel)]="form.brand" />
                    </div>
                    <div>
                        <label class="block text-sm font-medium mb-1">Category</label>
                        <p-select class="w-full" [options]="categoryOptions()" [(ngModel)]="form.categoryId" optionLabel="label" optionValue="value" [showClear]="true" placeholder="None" appendTo="body" styleClass="w-full" />
                    </div>
                    <div>
                        <label class="block text-sm font-medium mb-1">Status</label>
                        <p-select class="w-full" [options]="statusOptions" [(ngModel)]="form.status" appendTo="body" styleClass="w-full" />
                    </div>
                </div>
                <div>
                    <label class="block text-sm font-medium mb-1">Description</label>
                    <textarea pTextarea class="w-full" rows="2" [(ngModel)]="form.description"></textarea>
                </div>

                <div>
                    <div class="flex items-center justify-between mb-2">
                        <label class="text-sm font-medium">Variants</label>
                        <p-button label="Add variant" icon="pi pi-plus" size="small" [text]="true" (onClick)="addVariantRow()" />
                    </div>
                    <table class="w-full text-sm">
                        <thead class="text-muted-color">
                            <tr><th class="text-left py-1">SKU</th><th class="text-left">Color</th><th class="text-left">Size</th><th class="text-left">Price</th><th></th></tr>
                        </thead>
                        <tbody>
                            @for (v of variants(); track $index) {
                                <tr>
                                    <td class="pr-2 py-1"><input pInputText class="w-full" [(ngModel)]="v.sku" placeholder="SKU" /></td>
                                    <td class="pr-2"><input pInputText class="w-full" [(ngModel)]="v.color" placeholder="Color" /></td>
                                    <td class="pr-2"><input pInputText class="w-full" [(ngModel)]="v.size" placeholder="Size (opt)" /></td>
                                    <td class="pr-2"><p-inputnumber [(ngModel)]="v.price" [min]="0" mode="decimal" [minFractionDigits]="2" styleClass="w-full" /></td>
                                    <td><p-button icon="pi pi-times" [text]="true" severity="danger" size="small" (onClick)="removeVariantRow($index, v)" /></td>
                                </tr>
                            }
                        </tbody>
                    </table>
                    @if (variants().length === 0) {
                        <div class="text-muted-color text-sm py-2">No variants — add at least one.</div>
                    }
                </div>

                @if (errorMessage()) {
                    <div class="text-red-600 dark:text-red-400 text-sm">{{ errorMessage() }}</div>
                }
            </div>
            <ng-template #footer>
                <p-button label="Cancel" [text]="true" (onClick)="dialogVisible = false" />
                <p-button label="Save" icon="pi pi-check" [loading]="saving()" (onClick)="save()" />
            </ng-template>
        </p-dialog>
    `
})
export class AdminProducts implements OnInit {
    private readonly catalog = inject(CatalogService);

    readonly products = signal<ProductSummary[]>([]);
    readonly totalRecords = signal(0);
    readonly loading = signal(false);
    readonly saving = signal(false);
    readonly editingId = signal<string | null>(null);
    readonly errorMessage = signal<string | null>(null);
    readonly variants = signal<VariantRow[]>([]);
    readonly categoryOptions = signal<{ label: string; value: string }[]>([]);

    readonly rows = 10;
    dialogVisible = false;
    private currentPage = 0;

    form: { name: string; brand: string; description: string; categoryId: string | null; status: string } = this.emptyForm();
    readonly statusOptions = ['DRAFT', 'ACTIVE', 'ARCHIVED'];

    ngOnInit(): void {
        this.catalog.categories().subscribe((categories: CategoryResponse[]) =>
            this.categoryOptions.set(categories.map((c) => ({ label: c.name, value: c.id })))
        );
    }

    load(event: TableLazyLoadEvent): void {
        this.currentPage = Math.floor((event.first ?? 0) / (event.rows ?? this.rows));
        this.loading.set(true);
        this.catalog.adminList(this.currentPage, event.rows ?? this.rows).subscribe({
            next: (result) => {
                this.products.set(result.content);
                this.totalRecords.set(result.totalElements);
                this.loading.set(false);
            },
            error: () => this.loading.set(false)
        });
    }

    /** Reload the current page (e.g. after a CSV import). */
    reload(): void {
        this.load({ first: this.currentPage * this.rows, rows: this.rows });
    }

    openCreate(): void {
        this.editingId.set(null);
        this.form = this.emptyForm();
        this.variants.set([this.emptyVariant()]);
        this.errorMessage.set(null);
        this.dialogVisible = true;
    }

    openEdit(product: ProductSummary): void {
        this.catalog.adminGet(product.id).subscribe((detail) => {
            this.editingId.set(detail.id);
            this.form = {
                name: detail.name,
                brand: detail.brand ?? '',
                description: detail.description ?? '',
                categoryId: detail.categoryId,
                status: detail.status
            };
            this.variants.set(detail.variants.map((v: VariantResponse) => ({
                id: v.id,
                sku: v.sku,
                color: v.attributes['Color'] ?? '',
                size: v.attributes['Size'] ?? '',
                price: v.price,
                weightGrams: v.weightGrams
            })));
            this.errorMessage.set(null);
            this.dialogVisible = true;
        });
    }

    addVariantRow(): void {
        this.variants.update((rows) => [...rows, this.emptyVariant()]);
    }

    removeVariantRow(index: number, row: VariantRow): void {
        if (row.id && this.editingId()) {
            this.catalog.deleteVariant(this.editingId()!, row.id).subscribe();
        }
        this.variants.update((rows) => rows.filter((_, i) => i !== index));
    }

    save(): void {
        this.errorMessage.set(null);
        if (!this.form.name.trim()) {
            this.errorMessage.set('Product name is required.');
            return;
        }
        const rows = this.variants().filter((v) => v.sku.trim() && v.price != null);
        this.saving.set(true);

        const request = {
            name: this.form.name.trim(),
            brand: this.form.brand,
            description: this.form.description,
            categoryId: this.form.categoryId,
            status: this.form.status
        };

        const editId = this.editingId();
        const persist = editId ? this.catalog.updateProduct(editId, request) : this.catalog.createProduct(request);
        persist.subscribe({
            next: (product) => {
                const newRows = rows.filter((v) => !v.id);
                const additions = newRows.map((v) =>
                    this.catalog.addVariant(product.id, {
                        sku: v.sku.trim(),
                        attributes: this.buildAttributes(v),
                        price: v.price,
                        weightGrams: v.weightGrams || 200
                    })
                );
                this.persistVariantsSequentially(additions, () => {
                    this.saving.set(false);
                    this.dialogVisible = false;
                    this.load({ first: this.currentPage * this.rows, rows: this.rows });
                });
            },
            error: (err) => {
                this.saving.set(false);
                this.errorMessage.set(err?.error?.detail ?? 'Could not save the product.');
            }
        });
    }

    remove(product: ProductSummary): void {
        this.catalog.deleteProduct(product.id).subscribe(() =>
            this.load({ first: this.currentPage * this.rows, rows: this.rows })
        );
    }

    statusSeverity(status: string): 'success' | 'danger' | 'warn' {
        return status === 'ACTIVE' ? 'success' : status === 'ARCHIVED' ? 'danger' : 'warn';
    }

    private persistVariantsSequentially(observables: ReturnType<CatalogService['addVariant']>[], done: () => void): void {
        if (observables.length === 0) {
            done();
            return;
        }
        const [next, ...rest] = observables;
        next.subscribe({
            next: () => this.persistVariantsSequentially(rest, done),
            error: (err) => {
                this.saving.set(false);
                this.errorMessage.set(err?.error?.detail ?? 'A variant could not be saved (duplicate SKU?).');
            }
        });
    }

    private buildAttributes(row: VariantRow): Record<string, string> {
        const attrs: Record<string, string> = {};
        if (row.color.trim()) attrs['Color'] = row.color.trim();
        if (row.size.trim()) attrs['Size'] = row.size.trim();
        return attrs;
    }

    private emptyForm() {
        return { name: '', brand: '', description: '', categoryId: null as string | null, status: 'ACTIVE' };
    }

    private emptyVariant(): VariantRow {
        return { sku: '', color: '', size: '', price: 0, weightGrams: 200 };
    }
}
