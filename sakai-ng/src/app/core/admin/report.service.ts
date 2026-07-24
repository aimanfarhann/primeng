import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

export interface DailyRow {
    date: string;
    grossRevenue: number;
    refunds: number;
    netRevenue: number;
    orders: number;
    units: number;
    averageOrderValue: number;
}

export interface ProductRow {
    productName: string;
    sku: string;
    units: number;
    revenue: number;
}

export interface CategoryRow {
    category: string;
    units: number;
    revenue: number;
}

export interface SalesReport {
    from: string;
    to: string;
    grossRevenue: number;
    refunds: number;
    netRevenue: number;
    orders: number;
    units: number;
    averageOrderValue: number;
    daily: DailyRow[];
    topProducts: ProductRow[];
    byCategory: CategoryRow[];
}

@Injectable({ providedIn: 'root' })
export class ReportService {
    private readonly http = inject(HttpClient);
    private readonly api = `${environment.apiUrl}/admin/reports`;

    sales(from?: string, to?: string): Observable<SalesReport> {
        return this.http.get<SalesReport>(`${this.api}/sales`, { params: this.range(from, to) });
    }

    /** The daily breakdown as a CSV blob (auth header added by the HTTP interceptor). */
    salesCsv(from?: string, to?: string): Observable<Blob> {
        return this.http.get(`${this.api}/sales.csv`, { params: this.range(from, to), responseType: 'blob' });
    }

    private range(from?: string, to?: string): HttpParams {
        let params = new HttpParams();
        if (from) {
            params = params.set('from', from);
        }
        if (to) {
            params = params.set('to', to);
        }
        return params;
    }
}
