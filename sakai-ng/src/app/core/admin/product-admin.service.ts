import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

export interface RowResult {
    line: number;
    sku: string;
    action: string;
    message: string;
}

export interface ImportReport {
    dryRun: boolean;
    committed: boolean;
    totalRows: number;
    okRows: number;
    errorRows: number;
    created: number;
    updated: number;
    rows: RowResult[];
}

@Injectable({ providedIn: 'root' })
export class ProductAdminService {
    private readonly http = inject(HttpClient);
    private readonly api = `${environment.apiUrl}/admin/products`;

    /** Uploads a product CSV. With {@code dryRun} the server validates and writes nothing. */
    importCsv(file: File, dryRun: boolean): Observable<ImportReport> {
        const form = new FormData();
        form.append('file', file);
        form.append('dryRun', String(dryRun));
        return this.http.post<ImportReport>(`${this.api}/import`, form);
    }

    exportCsv(): Observable<Blob> {
        return this.http.get(`${this.api}/export.csv`, { responseType: 'blob' });
    }
}
