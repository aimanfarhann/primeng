import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';
import { Page } from '@/app/core/catalog/catalog.models';

export interface AuditEntry {
    id: string;
    adminEmail: string | null;
    action: string;
    path: string;
    entityType: string | null;
    entityId: string | null;
    statusCode: number | null;
    ip: string | null;
    at: string;
}

@Injectable({ providedIn: 'root' })
export class AuditService {
    private readonly http = inject(HttpClient);
    private readonly api = `${environment.apiUrl}/admin/audit-log`;

    list(page: number, size: number, entityType?: string): Observable<Page<AuditEntry>> {
        let params = new HttpParams().set('page', page).set('size', size);
        if (entityType) {
            params = params.set('entityType', entityType);
        }
        return this.http.get<Page<AuditEntry>>(this.api, { params });
    }
}
