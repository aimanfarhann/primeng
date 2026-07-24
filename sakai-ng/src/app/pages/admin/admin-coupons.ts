import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DialogModule } from 'primeng/dialog';
import { InputNumberModule } from 'primeng/inputnumber';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { CouponAdminService, CouponRequest, CouponResponse } from '@/app/core/admin/coupon-admin.service';
import { PricePipe } from '@/app/shared/price.pipe';

@Component({
    selector: 'app-admin-coupons',
    standalone: true,
    imports: [FormsModule, ButtonModule, CheckboxModule, DialogModule, InputNumberModule, InputTextModule, SelectModule, TableModule, TagModule, PricePipe],
    template: `
        <div class="card">
            <div class="flex items-center justify-between mb-4">
                <h2 class="text-xl font-semibold m-0">Coupons</h2>
                <p-button label="New Coupon" icon="pi pi-plus" (onClick)="openCreate()" />
            </div>
            <p-table [value]="coupons()" [loading]="loading()" dataKey="id">
                <ng-template #header><tr><th>Code</th><th>Type</th><th>Value</th><th>Min spend</th><th>Usage</th><th>Active</th><th style="width:7rem"></th></tr></ng-template>
                <ng-template #body let-c>
                    <tr>
                        <td class="font-mono font-medium">{{ c.code }}</td>
                        <td>{{ c.type }}</td>
                        <td>{{ c.type === 'PERCENT' ? c.value + '%' : (c.value | price) }}</td>
                        <td>{{ c.minSubtotal | price }}</td>
                        <td>{{ c.usageCount }}{{ c.usageLimit ? ' / ' + c.usageLimit : '' }}</td>
                        <td><p-tag [value]="c.active ? 'Active' : 'Inactive'" [severity]="c.active ? 'success' : 'secondary'" /></td>
                        <td>
                            <p-button icon="pi pi-pencil" [text]="true" (onClick)="openEdit(c)" />
                            <p-button icon="pi pi-trash" [text]="true" severity="danger" (onClick)="remove(c)" />
                        </td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="7" class="text-center text-muted-color py-8">No coupons.</td></tr></ng-template>
            </p-table>
        </div>

        <p-dialog [(visible)]="dialogVisible" [modal]="true" [style]="{ width: '32rem' }" [header]="editingId() ? 'Edit coupon' : 'New coupon'">
            <div class="grid grid-cols-2 gap-3">
                <div class="col-span-2"><label class="block text-sm mb-1">Code</label><input pInputText class="w-full" [(ngModel)]="form.code" [disabled]="!!editingId()" /></div>
                <div><label class="block text-sm mb-1">Type</label><p-select class="w-full" [options]="['PERCENT','FIXED']" [(ngModel)]="form.type" appendTo="body" styleClass="w-full" /></div>
                <div><label class="block text-sm mb-1">Value</label><p-inputnumber [(ngModel)]="form.value" [min]="0" styleClass="w-full" /></div>
                <div><label class="block text-sm mb-1">Min spend</label><p-inputnumber [(ngModel)]="form.minSubtotal" [min]="0" styleClass="w-full" /></div>
                <div><label class="block text-sm mb-1">Max discount</label><p-inputnumber [(ngModel)]="form.maxDiscount" [min]="0" styleClass="w-full" /></div>
                <div><label class="block text-sm mb-1">Usage limit</label><p-inputnumber [(ngModel)]="form.usageLimit" [min]="0" styleClass="w-full" /></div>
                <div><label class="block text-sm mb-1">Per-user limit</label><p-inputnumber [(ngModel)]="form.perUserLimit" [min]="0" styleClass="w-full" /></div>
                <div class="col-span-2 flex items-center gap-2"><p-checkbox [(ngModel)]="form.active" binary inputId="active" /><label for="active">Active</label></div>
            </div>
            <ng-template #footer>
                <p-button label="Cancel" [text]="true" (onClick)="dialogVisible=false" />
                <p-button label="Save" icon="pi pi-check" [loading]="saving()" (onClick)="save()" />
            </ng-template>
        </p-dialog>
    `
})
export class AdminCoupons implements OnInit {
    private readonly service = inject(CouponAdminService);
    private readonly messages = inject(MessageService);

    readonly coupons = signal<CouponResponse[]>([]);
    readonly loading = signal(false);
    readonly saving = signal(false);
    readonly editingId = signal<string | null>(null);

    dialogVisible = false;
    form: CouponRequest = this.empty();

    ngOnInit(): void {
        this.reload();
    }

    reload(): void {
        this.loading.set(true);
        this.service.list().subscribe({ next: (c) => { this.coupons.set(c); this.loading.set(false); }, error: () => this.loading.set(false) });
    }

    openCreate(): void {
        this.editingId.set(null);
        this.form = this.empty();
        this.dialogVisible = true;
    }

    openEdit(c: CouponResponse): void {
        this.editingId.set(c.id);
        this.form = { code: c.code, type: c.type, value: c.value, minSubtotal: c.minSubtotal, maxDiscount: c.maxDiscount, usageLimit: c.usageLimit, perUserLimit: c.perUserLimit, active: c.active };
        this.dialogVisible = true;
    }

    save(): void {
        this.saving.set(true);
        const id = this.editingId();
        const op = id ? this.service.update(id, this.form) : this.service.create(this.form);
        op.subscribe({
            next: () => { this.saving.set(false); this.dialogVisible = false; this.messages.add({ severity: 'success', summary: 'Saved' }); this.reload(); },
            error: () => this.saving.set(false)
        });
    }

    remove(c: CouponResponse): void {
        this.service.delete(c.id).subscribe(() => { this.messages.add({ severity: 'success', summary: 'Deleted' }); this.reload(); });
    }

    private empty(): CouponRequest {
        return { code: '', type: 'PERCENT', value: 10, minSubtotal: 0, maxDiscount: null, usageLimit: null, perUserLimit: null, active: true };
    }
}
