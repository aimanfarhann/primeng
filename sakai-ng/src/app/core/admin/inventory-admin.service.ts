import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';
import { Page } from '@/app/core/catalog/catalog.models';

export interface InventoryRow {
    variantId: string;
    sku: string;
    productName: string;
    onHand: number;
    reserved: number;
    available: number;
}

export interface LowStockRow {
    variantId: string;
    sku: string;
    productName: string;
    available: number;
    threshold: number;
}

@Injectable({ providedIn: 'root' })
export class InventoryAdminService {
    private readonly http = inject(HttpClient);
    private readonly api = `${environment.apiUrl}/admin/inventory`;

    list(page: number, size: number): Observable<Page<InventoryRow>> {
        const params = new HttpParams().set('page', page).set('size', size);
        return this.http.get<Page<InventoryRow>>(this.api, { params });
    }

    lowStock(): Observable<LowStockRow[]> {
        return this.http.get<LowStockRow[]>(`${this.api}/low-stock`);
    }

    adjust(variantId: string, delta: number, note?: string): Observable<InventoryRow> {
        return this.http.post<InventoryRow>(`${this.api}/${variantId}/adjust`, { delta, note });
    }
}
