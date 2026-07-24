import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { AuditEntry, AuditService } from '@/app/core/admin/audit.service';

/** Append-only trail of admin mutations: who changed what, when, and the result. */
@Component({
    selector: 'app-admin-audit',
    standalone: true,
    imports: [DatePipe, TableModule, TagModule],
    template: `
        <div class="card">
            <h2 class="text-xl font-semibold mb-4">Audit log</h2>
            <p-table
                [value]="rows()"
                [lazy]="true"
                (onLazyLoad)="load($event)"
                [paginator]="true"
                [rows]="pageSize"
                [totalRecords]="total()"
                [loading]="loading()"
                dataKey="id"
            >
                <ng-template #header>
                    <tr><th style="width:14rem">When</th><th>Admin</th><th>Action</th><th>Path</th><th class="text-right">Status</th></tr>
                </ng-template>
                <ng-template #body let-row>
                    <tr>
                        <td>{{ row.at | date: 'medium' }}</td>
                        <td>{{ row.adminEmail ?? '—' }}</td>
                        <td><p-tag [value]="row.action" [severity]="severity(row.action)" /></td>
                        <td class="font-mono text-sm break-all">{{ row.path }}</td>
                        <td class="text-right">{{ row.statusCode ?? '—' }}</td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="5" class="text-center text-muted-color py-8">No admin activity yet.</td></tr></ng-template>
            </p-table>
        </div>
    `
})
export class AdminAudit {
    private readonly service = inject(AuditService);

    readonly rows = signal<AuditEntry[]>([]);
    readonly total = signal(0);
    readonly loading = signal(false);
    readonly pageSize = 25;

    private page = 0;

    load(event: TableLazyLoadEvent): void {
        this.page = Math.floor((event.first ?? 0) / this.pageSize);
        this.loading.set(true);
        this.service.list(this.page, this.pageSize).subscribe({
            next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
            error: () => this.loading.set(false)
        });
    }

    severity(action: string): 'success' | 'info' | 'warn' | 'danger' {
        switch (action) {
            case 'POST':
                return 'success';
            case 'DELETE':
                return 'danger';
            case 'PATCH':
            case 'PUT':
                return 'warn';
            default:
                return 'info';
        }
    }
}
