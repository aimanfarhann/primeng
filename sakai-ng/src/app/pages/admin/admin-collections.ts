import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { InputNumberModule } from 'primeng/inputnumber';
import { InputTextModule } from 'primeng/inputtext';
import { MultiSelectModule } from 'primeng/multiselect';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { CollectionRequest, CollectionResponse } from '@/app/core/catalog/catalog.models';

@Component({
    selector: 'app-admin-collections',
    standalone: true,
    imports: [FormsModule, ButtonModule, CheckboxModule, DialogModule, InputNumberModule, InputTextModule, MultiSelectModule, TableModule, TagModule],
    template: `
        <div class="card">
            <div class="flex items-center justify-between mb-4">
                <h2 class="text-xl font-semibold m-0">Collections</h2>
                <p-button label="New Collection" icon="pi pi-plus" (onClick)="openCreate()" />
            </div>
            <p-table [value]="collections()" [loading]="loading()" dataKey="id">
                <ng-template #header><tr><th>Name</th><th>Slug</th><th>Products</th><th>Active</th><th style="width:7rem"></th></tr></ng-template>
                <ng-template #body let-c>
                    <tr>
                        <td class="font-medium">{{ c.name }}</td>
                        <td class="font-mono text-sm">{{ c.slug }}</td>
                        <td>{{ c.products.length }}</td>
                        <td><p-tag [value]="c.active ? 'Active' : 'Hidden'" [severity]="c.active ? 'success' : 'secondary'" /></td>
                        <td>
                            <p-button icon="pi pi-pencil" [text]="true" (onClick)="openEdit(c)" />
                            <p-button icon="pi pi-trash" [text]="true" severity="danger" (onClick)="remove(c)" />
                        </td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="5" class="text-center text-muted-color py-8">No collections.</td></tr></ng-template>
            </p-table>
        </div>

        <p-dialog [(visible)]="dialogVisible" [modal]="true" [style]="{ width: '36rem' }" [header]="editingId() ? 'Edit collection' : 'New collection'">
            <div class="flex flex-col gap-3">
                <div><label class="block text-sm mb-1">Name</label><input pInputText class="w-full" [(ngModel)]="form.name" /></div>
                <div><label class="block text-sm mb-1">Description</label><input pInputText class="w-full" [(ngModel)]="form.description" /></div>
                <div><label class="block text-sm mb-1">Hero image URL</label><input pInputText class="w-full" [(ngModel)]="form.heroImage" /></div>
                <div class="flex gap-3">
                    <div><label class="block text-sm mb-1">Sort order</label><p-inputnumber [(ngModel)]="form.sortOrder" [min]="0" styleClass="w-full" /></div>
                    <div class="flex items-center gap-2 mt-6"><p-checkbox [(ngModel)]="form.active" binary inputId="cactive" /><label for="cactive">Active</label></div>
                </div>
                <div>
                    <label class="block text-sm mb-1">Products</label>
                    <p-multiselect class="w-full" [options]="productOptions()" [(ngModel)]="form.productIds" optionLabel="label" optionValue="value" placeholder="Pick products" appendTo="body" [filter]="true" styleClass="w-full" />
                </div>
            </div>
            <ng-template #footer>
                <p-button label="Cancel" [text]="true" (onClick)="dialogVisible = false" />
                <p-button label="Save" icon="pi pi-check" [loading]="saving()" (onClick)="save()" />
            </ng-template>
        </p-dialog>
    `
})
export class AdminCollections implements OnInit {
    private readonly catalog = inject(CatalogService);
    private readonly messages = inject(MessageService);

    readonly collections = signal<CollectionResponse[]>([]);
    readonly productOptions = signal<{ label: string; value: string }[]>([]);
    readonly loading = signal(false);
    readonly saving = signal(false);
    readonly editingId = signal<string | null>(null);

    dialogVisible = false;
    form: CollectionRequest = this.empty();

    ngOnInit(): void {
        this.reload();
        this.catalog.adminList(0, 200).subscribe((page) =>
            this.productOptions.set(page.content.map((p) => ({ label: p.name, value: p.id }))));
    }

    reload(): void {
        this.loading.set(true);
        this.catalog.adminCollections().subscribe({
            next: (c) => { this.collections.set(c); this.loading.set(false); },
            error: () => this.loading.set(false)
        });
    }

    openCreate(): void {
        this.editingId.set(null);
        this.form = this.empty();
        this.dialogVisible = true;
    }

    openEdit(c: CollectionResponse): void {
        this.editingId.set(c.id);
        this.form = {
            name: c.name, slug: c.slug, description: c.description ?? '', heroImage: c.heroImage ?? '',
            sortOrder: c.sortOrder, active: c.active, productIds: c.products.map((p) => p.id)
        };
        this.dialogVisible = true;
    }

    save(): void {
        this.saving.set(true);
        const id = this.editingId();
        const op = id ? this.catalog.updateCollection(id, this.form) : this.catalog.createCollection(this.form);
        op.subscribe({
            next: () => { this.saving.set(false); this.dialogVisible = false; this.messages.add({ severity: 'success', summary: 'Saved' }); this.reload(); },
            error: () => this.saving.set(false)
        });
    }

    remove(c: CollectionResponse): void {
        this.catalog.deleteCollection(c.id).subscribe(() => { this.messages.add({ severity: 'success', summary: 'Deleted' }); this.reload(); });
    }

    private empty(): CollectionRequest {
        return { name: '', description: '', heroImage: '', sortOrder: 0, active: true, productIds: [] };
    }
}
